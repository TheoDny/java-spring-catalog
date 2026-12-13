package com.catalog.order;

import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.common.error.Errors;
import com.catalog.identity.TokenHasher;

@Service
public class OrderAccessService {

    private final SaleOrderRepository orders;
    private final TokenHasher tokenHasher;
    private final OrderViewService views;

    public OrderAccessService(SaleOrderRepository orders, TokenHasher tokenHasher, OrderViewService views) {
        this.orders = orders;
        this.tokenHasher = tokenHasher;
        this.views = views;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> access(String token) {
        SaleOrder order = orders.findByAccessTokenHash(tokenHasher.hash(token))
                .filter(o -> o.getStatus() != SaleOrderStatus.PREORDER)
                .orElseThrow(Errors::notFound);
        return views.accessDetail(order);
    }
}
