package com.catalog.staff;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.audit.ApplicationLogAction;
import com.catalog.audit.ApplicationLogResources;
import com.catalog.audit.ApplicationLogService;
import com.catalog.common.SecurityHelper;
import com.catalog.common.api.PageResponse;
import com.catalog.common.api.Pagination;
import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.Errors;
import com.catalog.catalog.Product;
import com.catalog.catalog.ProductRepository;
import com.catalog.supplier.ProductSupplierRepository;
import com.catalog.supplier.Supplier;
import com.catalog.supplier.SupplierRepository;

@Service
public class StaffSupplierService {

    private static final int PAGE_SIZE = 50;

    private final SupplierRepository suppliers;
    private final ProductSupplierRepository links;
    private final ProductRepository products;

    private final ApplicationLogService applicationLogs;

    public StaffSupplierService(
            SupplierRepository suppliers,
            ProductSupplierRepository links,
            ProductRepository products,
            ApplicationLogService applicationLogs) {
        this.suppliers = suppliers;
        this.links = links;
        this.products = products;
        this.applicationLogs = applicationLogs;
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> list(String q, int page) {
        SecurityHelper.requireEmployeePlus();
        Page<Supplier> result = Pagination.load(page, PAGE_SIZE, Sort.by("name"), p -> q == null || q.isBlank()
                ? suppliers.findAllByOrderByNameAsc(p)
                : suppliers.search(q, p));
        return Pagination.of(page, PAGE_SIZE, result.getTotalElements(), result.getContent().stream().map(this::summary).toList());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> get(UUID id) {
        SecurityHelper.requireEmployeePlus();
        Supplier supplier = suppliers.findById(id).orElseThrow(Errors::notFound);
        List<Map<String, Object>> linkedProducts = links.findBySupplierId(id).stream()
                .map(link -> {
                    Product product = this.products.findById(link.getId().getProductId()).orElseThrow(Errors::notFound);
                    return Map.<String, Object>of(
                            "id", product.getId(),
                            "sku", product.getSku(),
                            "name", product.getName());
                })
                .toList();
        Map<String, Object> map = detail(supplier);
        map.put("products", linkedProducts);
        return map;
    }

    @Transactional
    public Map<String, Object> create(StaffSupplierDto.CreateRequest request) {
        SecurityHelper.requireManagerPlus();
        validate(request.name(), request.description());
        if (suppliers.findByNameIgnoreCase(request.name()).isPresent()) {
            throw Errors.conflict(ErrorCode.EMAIL_TAKEN, "Name in use.");
        }
        Supplier supplier = new Supplier();
        supplier.setName(request.name().trim());
        supplier.setDescription(request.description().trim());
        Supplier saved = suppliers.save(supplier);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.SUPPLIER_CREATED,
                ApplicationLogResources.SUPPLIER,
                saved.getId(),
                "Created supplier " + saved.getName() + ".");
        return detail(saved);
    }

    @Transactional
    public Map<String, Object> patch(UUID id, StaffSupplierDto.PatchRequest request) {
        SecurityHelper.requireManagerPlus();
        Supplier supplier = suppliers.findById(id).orElseThrow(Errors::notFound);
        if (request.version() != supplier.getVersion()) {
            throw Errors.conflict(ErrorCode.VERSION_CONFLICT, "Stale version.");
        }
        if (suppliers.findByNameIgnoreCase(request.name()).filter(s -> !s.getId().equals(id)).isPresent()) {
            throw Errors.conflict(ErrorCode.EMAIL_TAKEN, "Name in use.");
        }
        supplier.setName(request.name().trim());
        supplier.setDescription(request.description().trim());
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.SUPPLIER_UPDATED,
                ApplicationLogResources.SUPPLIER,
                supplier.getId(),
                "Updated supplier " + supplier.getName() + ".");
        return detail(supplier);
    }

    private Map<String, Object> summary(Supplier supplier) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", supplier.getId());
        map.put("name", supplier.getName());
        map.put("description", supplier.getDescription());
        map.put("updatedAt", supplier.getUpdatedAt());
        map.put("productCount", links.countByIdSupplierId(supplier.getId()));
        return map;
    }

    private Map<String, Object> detail(Supplier supplier) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", supplier.getId());
        map.put("name", supplier.getName());
        map.put("description", supplier.getDescription());
        map.put("version", supplier.getVersion());
        map.put("updatedAt", supplier.getUpdatedAt());
        return map;
    }

    private static void validate(String name, String description) {
        if (name == null || name.isBlank() || name.length() > 120) {
            throw Errors.validation("Invalid name.");
        }
        if (description == null || description.isBlank() || description.length() > 2000) {
            throw Errors.validation("Invalid description.");
        }
    }
}
