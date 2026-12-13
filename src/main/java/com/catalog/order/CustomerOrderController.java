package com.catalog.order;

import java.util.Map;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.catalog.common.api.PageResponse;

@RestController
@RequestMapping("/api/v1/account/orders")
public class CustomerOrderController {

    private final CustomerOrderService orders;

    public CustomerOrderController(CustomerOrderService orders) {
        this.orders = orders;
    }

    @GetMapping
    public PageResponse<Map<String, Object>> list(@RequestParam String list, @RequestParam(defaultValue = "1") int page) {
        return orders.list(list, page);
    }

    @GetMapping("/{orderId}")
    public Map<String, Object> detail(@PathVariable UUID orderId) {
        return orders.detail(orderId);
    }

    @PostMapping("/{orderId}/pay")
    public Map<String, Object> pay(@PathVariable UUID orderId) {
        return orders.pay(orderId);
    }

    @PostMapping("/{orderId}/cancel")
    public Object cancel(@PathVariable UUID orderId) {
        return orders.cancel(orderId);
    }
}
