package com.catalog.staff;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.audit.ApplicationLogAction;
import com.catalog.audit.ApplicationLogResources;
import com.catalog.audit.ApplicationLogService;
import com.catalog.catalog.Product;
import com.catalog.catalog.ProductRepository;
import com.catalog.common.ReferenceSequences;
import com.catalog.common.SecurityHelper;
import com.catalog.common.api.PageResponse;
import com.catalog.common.api.Pagination;
import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.Errors;
import com.catalog.identity.Account;
import com.catalog.identity.AccountRepository;
import com.catalog.restock.RestockLine;
import com.catalog.restock.RestockOrder;
import com.catalog.restock.RestockOrderRepository;
import com.catalog.restock.RestockStatus;
import com.catalog.stock.StockService;
import com.catalog.supplier.ProductSupplierId;
import com.catalog.supplier.ProductSupplierRepository;
import com.catalog.supplier.Supplier;
import com.catalog.supplier.SupplierRepository;

import jakarta.persistence.criteria.Predicate;

@Service
public class StaffRestockService {

    private static final int PAGE_SIZE = 50;

    private final RestockOrderRepository restocks;
    private final SupplierRepository suppliers;
    private final ProductRepository products;
    private final ProductSupplierRepository productSuppliers;
    private final AccountRepository accounts;
    private final ReferenceSequences references;
    private final StockService stock;
    private final ApplicationLogService applicationLogs;

    public StaffRestockService(
            RestockOrderRepository restocks,
            SupplierRepository suppliers,
            ProductRepository products,
            ProductSupplierRepository productSuppliers,
            AccountRepository accounts,
            ReferenceSequences references,
            StockService stock,
            ApplicationLogService applicationLogs) {
        this.restocks = restocks;
        this.suppliers = suppliers;
        this.products = products;
        this.productSuppliers = productSuppliers;
        this.accounts = accounts;
        this.references = references;
        this.stock = stock;
        this.applicationLogs = applicationLogs;
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> list(String status, String q, int page) {
        SecurityHelper.requireEmployeePlus();
        RestockStatus statusEnum = null;
        if (status != null && !status.isBlank()) {
            try {
                statusEnum = RestockStatus.valueOf(status);
            } catch (IllegalArgumentException ex) {
                throw Errors.validation("Invalid status.");
            }
        }
        Specification<RestockOrder> spec = listSpec(statusEnum, q);
        Page<RestockOrder> result = Pagination.load(
                page, PAGE_SIZE, Sort.by(Sort.Direction.DESC, "createdAt"), p -> restocks.findAll(spec, p));
        return Pagination.of(page, PAGE_SIZE, result.getTotalElements(), result.getContent().stream().map(this::summary).toList());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> get(UUID restockId) {
        SecurityHelper.requireEmployeePlus();
        return detail(restock(restockId));
    }

    @Transactional
    public Map<String, Object> create(StaffRestockDto.CreateRequest request) {
        SecurityHelper.requireEmployeePlus();
        Supplier supplier = suppliers.findById(request.supplierId()).orElseThrow(Errors::notFound);
        Account creator = accounts.findById(SecurityHelper.requirePrincipal().accountId()).orElseThrow(Errors::notFound);
        RestockOrder order = new RestockOrder();
        order.setReference(references.nextRestockReference());
        order.setSupplier(supplier);
        order.setSupplierName(supplier.getName());
        order.setStatus(RestockStatus.DRAFT);
        order.setCreatedBy(creator);
        RestockOrder saved = restocks.save(order);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.RESTOCK_CREATED,
                ApplicationLogResources.RESTOCK,
                saved.getId(),
                "Created restock " + saved.getReference() + ".");
        return written(saved);
    }

    @Transactional
    public Map<String, Object> patch(UUID restockId, StaffRestockDto.PatchRequest request) {
        SecurityHelper.requireEmployeePlus();
        RestockOrder order = restock(restockId);
        requireDraft(order);
        if (request.version() != order.getVersion()) {
            throw Errors.conflict(ErrorCode.VERSION_CONFLICT, "Stale version.");
        }
        boolean manager = SecurityHelper.requirePrincipal().isManagerPlus();
        order.getLines().clear();
        short sort = 0;
        Set<UUID> seen = new HashSet<>();
        for (StaffRestockDto.LineInput line : request.lines()) {
            if (line.orderedQuantity() < 1 || !seen.add(line.productId())) {
                throw Errors.validation("Invalid line.");
            }
            if (!productSuppliers.existsById(new ProductSupplierId(line.productId(), order.getSupplier().getId()))) {
                throw Errors.validation("Product not linked to supplier.");
            }
            Product product = products.findById(line.productId()).orElseThrow(Errors::notFound);
            RestockLine entity = new RestockLine();
            entity.setRestockOrder(order);
            entity.setProduct(product);
            entity.setSku(product.getSku());
            entity.setName(product.getName());
            entity.setOrderedQuantity(line.orderedQuantity());
            entity.setSortOrder(sort++);
            if (manager && line.comment() != null) {
                entity.setComment(line.comment());
            }
            order.getLines().add(entity);
        }
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.RESTOCK_UPDATED,
                ApplicationLogResources.RESTOCK,
                order.getId(),
                "Updated restock " + order.getReference() + ".");
        return written(order);
    }

    @Transactional
    public void delete(UUID restockId) {
        SecurityHelper.requireEmployeePlus();
        RestockOrder order = restock(restockId);
        requireDraft(order);
        restocks.delete(order);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.RESTOCK_DELETED,
                ApplicationLogResources.RESTOCK,
                restockId,
                "Deleted restock " + order.getReference() + ".");
    }

    @Transactional
    public Map<String, Object> send(UUID restockId) {
        SecurityHelper.requireEmployeePlus();
        RestockOrder order = restock(restockId);
        requireDraft(order);
        if (order.getLines().isEmpty()) {
            throw Errors.conflict(ErrorCode.CANCEL_NOT_ALLOWED, "No lines.");
        }
        Account sender = accounts.findById(SecurityHelper.requirePrincipal().accountId()).orElseThrow(Errors::notFound);
        order.setStatus(RestockStatus.SENT);
        order.setSentBy(sender);
        order.setSentAt(Instant.now());
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.RESTOCK_SENT,
                ApplicationLogResources.RESTOCK,
                order.getId(),
                "Sent restock " + order.getReference() + ".");
        return written(order);
    }

    @Transactional
    public Map<String, Object> decision(UUID restockId, StaffRestockDto.DecisionRequest request) {
        SecurityHelper.requireEmployeePlus();
        RestockOrder order = restock(restockId);
        if (order.getStatus() != RestockStatus.SENT) {
            throw Errors.conflict(ErrorCode.CANCEL_NOT_ALLOWED, "Not sent.");
        }
        if (request.version() != order.getVersion()) {
            throw Errors.conflict(ErrorCode.VERSION_CONFLICT, "Stale version.");
        }
        Account actor = accounts.findById(SecurityHelper.requirePrincipal().accountId()).orElseThrow(Errors::notFound);
        Map<UUID, Integer> accepted = new HashMap<>();
        for (StaffRestockDto.AcceptedLine line : request.accepted()) {
            accepted.put(line.productId(), line.acceptedQuantity());
        }
        int positives = 0;
        int zeros = 0;
        for (RestockLine line : order.getLines()) {
            int qty = accepted.getOrDefault(line.getProduct().getId(), line.getOrderedQuantity());
            if (qty < 0 || qty > line.getOrderedQuantity()) {
                throw Errors.validation("Invalid accepted quantity.");
            }
            line.setAcceptedQuantity(qty);
            if (qty > 0) {
                positives++;
                stock.acceptRestock(line.getProduct(), qty, order.getReference(), actor);
            } else {
                zeros++;
            }
        }
        if (positives == 0) {
            order.setStatus(RestockStatus.REFUSED);
        } else if (zeros > 0) {
            order.setStatus(RestockStatus.PARTIALLY_ACCEPTED);
        } else {
            order.setStatus(RestockStatus.ACCEPTED);
        }
        order.setDecidedBy(actor);
        order.setDecidedAt(Instant.now());
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.RESTOCK_DECISION,
                ApplicationLogResources.RESTOCK,
                order.getId(),
                "Recorded restock decision " + order.getStatus().name() + " for " + order.getReference() + ".");
        return written(order);
    }

    private RestockOrder restock(UUID id) {
        return restocks.findFetchedById(id).orElseThrow(Errors::notFound);
    }

    private static void requireDraft(RestockOrder order) {
        if (order.getStatus() != RestockStatus.DRAFT) {
            throw Errors.conflict(ErrorCode.CANCEL_NOT_ALLOWED, "Not a draft.");
        }
    }

    private Specification<RestockOrder> listSpec(RestockStatus status, String q) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("reference")), pattern),
                        cb.like(cb.lower(root.get("supplierName")), pattern)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Map<String, Object> summary(RestockOrder order) {
        return Map.of(
                "id", order.getId(),
                "reference", order.getReference(),
                "supplierName", order.getSupplierName(),
                "status", order.getStatus().name(),
                "lineCount", order.getLines().size(),
                "createdAt", order.getCreatedAt());
    }

    private Map<String, Object> written(RestockOrder order) {
        restocks.flush();
        return detail(order);
    }

    private Map<String, Object> detail(RestockOrder order) {
        List<Map<String, Object>> lines = order.getLines().stream()
                .sorted((a, b) -> Short.compare(a.getSortOrder(), b.getSortOrder()))
                .map(line -> {
                    Map<String, Object> map = new HashMap<>();
                    map.put("productId", line.getProduct().getId());
                    map.put("sku", line.getSku());
                    map.put("name", line.getName());
                    map.put("orderedQuantity", line.getOrderedQuantity());
                    map.put("acceptedQuantity", line.getAcceptedQuantity());
                    map.put("comment", line.getComment());
                    map.put("sortOrder", line.getSortOrder());
                    return map;
                })
                .toList();
        Map<String, Object> map = new HashMap<>();
        map.put("id", order.getId());
        map.put("reference", order.getReference());
        map.put("status", order.getStatus().name());
        map.put("supplierId", order.getSupplier().getId());
        map.put("supplierName", order.getSupplierName());
        map.put("createdBy", order.getCreatedBy().getId());
        map.put("sentBy", order.getSentBy() == null ? null : order.getSentBy().getId());
        map.put("decidedBy", order.getDecidedBy() == null ? null : order.getDecidedBy().getId());
        map.put("sentAt", order.getSentAt());
        map.put("decidedAt", order.getDecidedAt());
        map.put("version", order.getVersion());
        map.put("createdAt", order.getCreatedAt());
        map.put("updatedAt", order.getUpdatedAt());
        map.put("lines", lines);
        return map;
    }
}
