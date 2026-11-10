package com.catalog.order;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class GuestOrderController {

    private final GuestOrderService guestOrders;
    private final OrderAccessService access;

    public GuestOrderController(GuestOrderService guestOrders, OrderAccessService access) {
        this.guestOrders = guestOrders;
        this.access = access;
    }

    @GetMapping("/preorders/unpaid/{token}")
    public Map<String, Object> unpaid(@PathVariable String token) {
        return guestOrders.unpaidDetail(token);
    }

    @PostMapping("/preorders/unpaid/{token}/pay")
    public Map<String, Object> pay(@PathVariable String token) {
        return guestOrders.pay(token);
    }

    @PostMapping("/preorders/unpaid/{token}/cancel")
    public Map<String, Object> cancel(@PathVariable String token) {
        return guestOrders.cancel(token);
    }

    @GetMapping("/orders/access/{token}")
    public Map<String, Object> access(@PathVariable String token) {
        return access.access(token);
    }
}
