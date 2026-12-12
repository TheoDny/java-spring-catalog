package com.catalog.order;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.audit.ApplicationLogAction;
import com.catalog.audit.ApplicationLogActorKind;
import com.catalog.audit.ApplicationLogResources;
import com.catalog.audit.ApplicationLogService;
import com.catalog.common.error.ErrorCode;

@Component
public class PreorderExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(PreorderExpiryJob.class);

    private final SaleOrderRepository orders;
    private final OrderCancellationService cancellation;
    private final ApplicationLogService applicationLogs;

    public PreorderExpiryJob(
            SaleOrderRepository orders,
            OrderCancellationService cancellation,
            ApplicationLogService applicationLogs) {
        this.orders = orders;
        this.cancellation = cancellation;
        this.applicationLogs = applicationLogs;
    }

    @Scheduled(fixedDelay = 60_000)
    @Transactional
    public void expirePreorders() {
        try {
            List<SaleOrder> expired = orders.findByStatusAndExpiresAtBefore(SaleOrderStatus.PREORDER, Instant.now());
            for (SaleOrder order : expired) {
                UUID id = order.getId();
                String reference = order.getReference();
                cancellation.hardDeletePreorder(order);
                applicationLogs.recordAudit(
                        ApplicationLogActorKind.SYSTEM,
                        null,
                        ApplicationLogAction.PREORDER_EXPIRED,
                        ApplicationLogResources.ORDER,
                        id,
                        "Expired PREORDER " + reference + ".");
                log.info("Expired preorder {}", reference);
            }
        } catch (RuntimeException ex) {
            log.error("Preorder expiry job failed", ex);
            applicationLogs.recordError(
                    ApplicationLogAction.JOB_FAILURE,
                    ApplicationLogActorKind.SYSTEM,
                    null,
                    ApplicationLogResources.ORDER,
                    null,
                    "Preorder expiry job failed.",
                    null,
                    null,
                    null,
                    ErrorCode.INTERNAL,
                    ex);
        }
    }
}
