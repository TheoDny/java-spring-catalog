package com.catalog.staff;

import java.util.Map;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.catalog.common.api.PageResponse;

@RestController
@RequestMapping("/api/v1/staff")
public class StaffOrderController {

    private final StaffOrderService orders;

    public StaffOrderController(StaffOrderService orders) {
        this.orders = orders;
    }

    @GetMapping("/orders")
    public PageResponse<Map<String, Object>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status) {
        return orders.list(page, q, status);
    }

    @GetMapping("/orders/{orderId}")
    public Map<String, Object> detail(@PathVariable UUID orderId) {
        return orders.detail(orderId);
    }

    @PostMapping("/orders/{orderId}/start-preparation")
    public Map<String, Object> startPreparation(@PathVariable UUID orderId) {
        return orders.startPreparation(orderId);
    }

    @PostMapping("/orders/{orderId}/dispatch")
    public Map<String, Object> dispatch(@PathVariable UUID orderId) {
        return orders.dispatch(orderId);
    }

    @PostMapping("/orders/{orderId}/mark-delivered")
    public Map<String, Object> markDelivered(@PathVariable UUID orderId) {
        return orders.markDelivered(orderId);
    }

    @PostMapping("/orders/{orderId}/cancel")
    public Map<String, Object> cancel(@PathVariable UUID orderId, @RequestBody StaffOrderDto.CancelRequest request) {
        return orders.cancelPlaced(orderId, request);
    }

    @PostMapping("/preorders/{orderId}/cancel")
    public Map<String, Object> cancelPreorder(@PathVariable UUID orderId, @RequestBody StaffOrderDto.CancelRequest request) {
        return orders.cancelPreorder(orderId, request);
    }
}
