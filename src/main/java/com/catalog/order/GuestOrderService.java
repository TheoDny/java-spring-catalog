package com.catalog.order;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.common.error.Errors;
import com.catalog.identity.TokenHasher;

@Service
public class GuestOrderService {

    private final SaleOrderRepository orders;
    private final TokenHasher tokenHasher;
    private final OrderViewService views;
    private final OrderPaymentService payment;
    private final OrderCancellationService cancellation;

    public GuestOrderService(
            SaleOrderRepository orders,
            TokenHasher tokenHasher,
            OrderViewService views,
            OrderPaymentService payment,
            OrderCancellationService cancellation) {
        this.orders = orders;
        this.tokenHasher = tokenHasher;
        this.views = views;
        this.payment = payment;
        this.cancellation = cancellation;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> unpaidDetail(String token) {
        SaleOrder order = requireUnpaid(token);
        return views.shopperDetail(order, null, false);
    }

    @Transactional
    public Map<String, Object> pay(String token) {
        SaleOrder order = requireUnpaid(token);
        payment.pay(order);
        return views.shopperDetail(order, null, false);
    }

    @Transactional
    public Map<String, Object> cancel(String token) {
        SaleOrder order = requireUnpaid(token);
        List<Map<String, Object>> restored = order.getLines().stream()
                .map(line -> Map.<String, Object>of("productId", line.getProduct().getId(), "quantity", line.getQuantity()))
                .toList();
        cancellation.hardDeletePreorder(order);
        return Map.of("deleted", true, "restoredLines", restored);
    }

    private SaleOrder requireUnpaid(String token) {
        return orders.findByUnpaidTokenHash(tokenHasher.hash(token))
                .filter(o -> o.getStatus() == SaleOrderStatus.PREORDER)
                .orElseThrow(Errors::notFound);
    }
}
