package com.catalog.order;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.audit.ApplicationLogAction;
import com.catalog.audit.ApplicationLogActorKind;
import com.catalog.audit.ApplicationLogResources;
import com.catalog.audit.ApplicationLogService;
import com.catalog.catalog.Product;
import com.catalog.catalog.ProductRepository;
import com.catalog.common.error.Errors;
import com.catalog.identity.TokenHasher;

@Service
public class GuestOrderService {

    private final SaleOrderRepository orders;
    private final ProductRepository products;
    private final TokenHasher tokenHasher;
    private final OrderViewService views;
    private final OrderPaymentService payment;
    private final OrderCancellationService cancellation;
    private final ApplicationLogService applicationLogs;

    public GuestOrderService(
            SaleOrderRepository orders,
            ProductRepository products,
            TokenHasher tokenHasher,
            OrderViewService views,
            OrderPaymentService payment,
            OrderCancellationService cancellation,
            ApplicationLogService applicationLogs) {
        this.orders = orders;
        this.products = products;
        this.tokenHasher = tokenHasher;
        this.views = views;
        this.payment = payment;
        this.cancellation = cancellation;
        this.applicationLogs = applicationLogs;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> unpaidDetail(String token) {
        SaleOrder order = requireUnpaid(token);
        return views.shopperDetail(order, null, false);
    }

    /** Places the PREORDER and includes `accessToken` once for paid-order detail. */
    @Transactional
    public Map<String, Object> pay(String token) {
        SaleOrder order = requireUnpaid(token);
        OrderPaymentService.PaidOrder paid = payment.pay(order);
        Map<String, Object> body = new HashMap<>(views.shopperDetail(paid.order(), null, false));
        body.put("accessToken", paid.accessToken());
        return body;
    }

    @Transactional
    public Map<String, Object> cancel(String token) {
        SaleOrder order = requireUnpaid(token);
        applicationLogs.recordAudit(
                ApplicationLogActorKind.GUEST,
                null,
                ApplicationLogAction.ORDER_CANCELLED,
                ApplicationLogResources.ORDER,
                order.getId(),
                "Cancelled PREORDER " + order.getReference() + ".");
        List<RestoredLine> snapshot = order.getLines().stream()
                .map(line -> new RestoredLine(line.getProduct().getId(), line.getQuantity()))
                .toList();
        cancellation.hardDeletePreorder(order);
        List<Map<String, Object>> restored = new ArrayList<>();
        for (RestoredLine line : snapshot) {
            int stock = products.findById(line.productId()).map(Product::getStockQuantity).orElse(0);
            restored.add(Map.of("productId", line.productId(), "quantity", Math.min(line.quantity(), Math.max(stock, 0))));
        }
        return Map.of("deleted", true, "restoredLines", restored);
    }

    private SaleOrder requireUnpaid(String token) {
        return orders.findByUnpaidTokenHash(tokenHasher.hash(token))
                .filter(o -> o.getStatus() == SaleOrderStatus.PREORDER)
                .orElseThrow(Errors::notFound);
    }

    private record RestoredLine(UUID productId, int quantity) {
    }
}
