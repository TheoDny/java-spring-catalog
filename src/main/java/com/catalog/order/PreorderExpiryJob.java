package com.catalog.order;

import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PreorderExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(PreorderExpiryJob.class);

    private final SaleOrderRepository orders;
    private final OrderCancellationService cancellation;

    public PreorderExpiryJob(SaleOrderRepository orders, OrderCancellationService cancellation) {
        this.orders = orders;
        this.cancellation = cancellation;
    }

    @Scheduled(fixedDelay = 60_000)
    @Transactional
    public void expirePreorders() {
        List<SaleOrder> expired = orders.findByStatusAndExpiresAtBefore(SaleOrderStatus.PREORDER, Instant.now());
        for (SaleOrder order : expired) {
            cancellation.hardDeletePreorder(order);
            log.info("Expired preorder {}", order.getReference());
        }
    }
}
