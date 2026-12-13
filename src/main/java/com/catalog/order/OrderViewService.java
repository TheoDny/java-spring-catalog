package com.catalog.order;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.identity.Account;
import com.catalog.storage.ImageStorageService;

@Service
public class OrderViewService {

    private final SaleOrderEventRepository events;
    private final DeliveryEventRepository deliveryEvents;
    private final DeliveryRepository deliveries;
    private final ImageStorageService images;

    public OrderViewService(
            SaleOrderEventRepository events,
            DeliveryEventRepository deliveryEvents,
            DeliveryRepository deliveries,
            ImageStorageService images) {
        this.events = events;
        this.deliveryEvents = deliveryEvents;
        this.deliveries = deliveries;
        this.images = images;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> shopperDetail(SaleOrder order, Account viewer, boolean includeGuestFields) {
        Map<String, Object> map = base(order);
        if (order.getStatus() == SaleOrderStatus.PREORDER && order.getExpiresAt() != null) {
            long seconds = Math.max(0, Duration.between(Instant.now(), order.getExpiresAt()).toSeconds());
            map.put("expiresAt", order.getExpiresAt());
            map.put("reservationSecondsLeft", seconds);
        }
        map.put("lines", lineMaps(order));
        map.put("address", addressMap(order));
        map.put("delivery", deliveryMap(order.getId()));
        map.put("orderTimeline", timeline(order.getId()));
        map.put("cancellationMotive", order.getCancellationMotive());
        map.put("actions", shopperActions(order, viewer));
        return map;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> accessDetail(SaleOrder order) {
        Map<String, Object> map = shopperDetail(order, null, false);
        map.put("actions", List.of());
        return map;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> staffDetail(SaleOrder order, Account viewer) {
        Map<String, Object> map = shopperDetail(order, viewer, false);
        map.put("actions", staffActions(order, viewer));
        Map<String, Object> actors = new HashMap<>();
        actors.put("preparingBy", nullableId(deliveries.findBySaleOrderId(order.getId()).map(Delivery::getPreparingBy).orElse(null)));
        actors.put("dispatchedBy", nullableId(deliveries.findBySaleOrderId(order.getId()).map(Delivery::getDispatchedBy).orElse(null)));
        actors.put("deliveredBy", nullableId(deliveries.findBySaleOrderId(order.getId()).map(Delivery::getDeliveredBy).orElse(null)));
        map.put("actors", actors);
        return map;
    }

    public Map<String, Object> listItem(SaleOrder order) {
        int itemCount = order.getLines().stream().mapToInt(SaleOrderLine::getQuantity).sum();
        Map<String, Object> map = new HashMap<>();
        map.put("id", order.getId());
        map.put("reference", order.getReference());
        map.put("createdAt", order.getCreatedAt());
        map.put("status", order.getStatus().name());
        map.put("totalTtc", order.getTotalTtc());
        map.put("itemCount", itemCount);
        return map;
    }

    private Map<String, Object> base(SaleOrder order) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", order.getId());
        map.put("reference", order.getReference());
        map.put("status", order.getStatus().name());
        map.put("shopperEmail", order.getShopperEmail());
        map.put("totalHt", order.getTotalHt());
        map.put("totalVat", order.getTotalVat());
        map.put("totalTtc", order.getTotalTtc());
        map.put("deliveryFee", java.math.BigDecimal.ZERO);
        map.put("deliveryServiceLabel", "Internal simulated delivery");
        return map;
    }

    private List<Map<String, Object>> lineMaps(SaleOrder order) {
        List<Map<String, Object>> lines = new ArrayList<>();
        for (SaleOrderLine line : order.getLines()) {
            Map<String, Object> row = new HashMap<>();
            row.put("productId", line.getProduct().getId());
            row.put("name", line.getName());
            row.put("imageUrl", line.getImage() == null ? null : images.publicUrl(line.getImage()));
            row.put("quantity", line.getQuantity());
            row.put("unitTtc", line.getUnitTtc());
            row.put("vatPercentage", line.getVatPercentage());
            row.put("lineHt", line.getLineHt());
            row.put("lineVat", line.getLineVat());
            row.put("lineTtc", line.getLineTtc());
            lines.add(row);
        }
        return lines;
    }

    private Map<String, Object> addressMap(SaleOrder order) {
        Map<String, Object> map = new HashMap<>();
        map.put("fullName", order.getAddressFullName());
        map.put("line1", order.getAddressLine1());
        map.put("line2", order.getAddressLine2());
        map.put("city", order.getAddressCity());
        map.put("postalCode", order.getAddressPostalCode());
        map.put("country", order.getAddressCountry());
        return map;
    }

    private Map<String, Object> deliveryMap(UUID orderId) {
        return deliveries.findBySaleOrderId(orderId)
                .map(d -> {
                    Map<String, Object> map = new HashMap<>();
                    map.put("status", d.getStatus());
                    map.put("reference", d.getReference());
                    map.put("timeline", deliveryEvents.findByDeliveryIdOrderByCreatedAtAsc(d.getId()).stream()
                            .map(e -> Map.<String, Object>of("status", e.getStatus(), "at", e.getCreatedAt()))
                            .toList());
                    return map;
                })
                .orElse(null);
    }

    private List<Map<String, Object>> timeline(UUID orderId) {
        return events.findBySaleOrderIdOrderByCreatedAtAsc(orderId).stream()
                .map(e -> Map.<String, Object>of("status", e.getStatus(), "at", e.getCreatedAt()))
                .toList();
    }

    private List<String> shopperActions(SaleOrder order, Account viewer) {
        if (viewer == null) {
            if (order.getStatus() == SaleOrderStatus.PREORDER) {
                return List.of("PAY", "CANCEL_PREORDER");
            }
            if (order.getStatus() == SaleOrderStatus.PLACED) {
                return List.of("CANCEL_PLACED");
            }
            return List.of();
        }
        if (order.getCustomer() == null || !order.getCustomer().getId().equals(viewer.getId())) {
            return List.of();
        }
        if (order.getStatus() == SaleOrderStatus.PREORDER) {
            return List.of("PAY", "CANCEL_PREORDER");
        }
        if (order.getStatus() == SaleOrderStatus.PLACED) {
            return List.of("CANCEL_PLACED");
        }
        return List.of();
    }

    private List<String> staffActions(SaleOrder order, Account viewer) {
        List<String> actions = new ArrayList<>();
        switch (order.getStatus()) {
            case PLACED -> actions.add("START_PREPARATION");
            case PREPARING -> actions.add("DISPATCH");
            case SHIPPED -> actions.add("MARK_DELIVERED");
            default -> { }
        }
        if (order.getStatus() == SaleOrderStatus.PLACED) {
            actions.add("CANCEL_PLACED");
        }
        if (order.getStatus() == SaleOrderStatus.PREORDER && viewer != null && viewer.getRole() == com.catalog.identity.AccountRole.ADMIN) {
            actions.add("CANCEL_PREORDER");
        }
        return actions;
    }

    private static UUID nullableId(Account account) {
        return account == null ? null : account.getId();
    }
}
