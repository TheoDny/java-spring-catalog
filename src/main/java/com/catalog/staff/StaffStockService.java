package com.catalog.staff;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.common.SecurityHelper;
import com.catalog.common.api.PageResponse;
import com.catalog.common.api.Pagination;
import com.catalog.common.error.Errors;
import com.catalog.stock.StockMovement;
import com.catalog.stock.StockMovementReason;
import com.catalog.stock.StockMovementRepository;

import jakarta.persistence.criteria.Predicate;

@Service
public class StaffStockService {

    private static final int PAGE_SIZE = 50;

    private final StockMovementRepository movements;

    public StaffStockService(StockMovementRepository movements) {
        this.movements = movements;
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> list(UUID productId, String reason, LocalDate from, LocalDate to, int page) {
        SecurityHelper.requireEmployeePlus();
        StockMovementReason reasonEnum = null;
        if (reason != null && !reason.isBlank()) {
            try {
                reasonEnum = StockMovementReason.valueOf(reason);
            } catch (IllegalArgumentException ex) {
                throw Errors.validation("Invalid reason.");
            }
        }
        Instant fromInstant = from == null ? null : from.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant toInstant = to == null ? null : to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        Specification<StockMovement> spec = movementSpec(productId, reasonEnum, fromInstant, toInstant);
        Page<StockMovement> result = Pagination.load(
                page, PAGE_SIZE, Sort.by(Sort.Direction.DESC, "createdAt"), p -> movements.findAll(spec, p));
        return Pagination.of(page, PAGE_SIZE, result.getTotalElements(), result.getContent().stream().map(this::row).toList());
    }

    private Specification<StockMovement> movementSpec(UUID productId, StockMovementReason reason, Instant from, Instant to) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (productId != null) {
                predicates.add(cb.equal(root.get("product").get("id"), productId));
            }
            if (reason != null) {
                predicates.add(cb.equal(root.get("reason"), reason));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThan(root.get("createdAt"), to));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Map<String, Object> row(StockMovement movement) {
        Map<String, Object> map = new java.util.HashMap<>();
        map.put("id", movement.getId());
        map.put("productId", movement.getProduct().getId());
        map.put("productName", movement.getProductName());
        map.put("sku", movement.getSku());
        map.put("delta", movement.getDelta());
        map.put("resultingQuantity", movement.getResultingQuantity());
        map.put("reason", movement.getReason().name());
        map.put("saleOrderReference", movement.getSaleOrderReference());
        map.put("restockReference", movement.getRestockReference());
        map.put("actorAccountId", movement.getActor() == null ? null : movement.getActor().getId());
        map.put("createdAt", movement.getCreatedAt());
        return map;
    }
}
