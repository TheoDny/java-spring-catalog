package com.catalog.order;

import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.audit.ApplicationLogAction;
import com.catalog.audit.ApplicationLogActorKind;
import com.catalog.audit.ApplicationLogResources;
import com.catalog.audit.ApplicationLogService;
import com.catalog.common.ReferenceSequences;
import com.catalog.common.SecurityHelper;
import com.catalog.identity.CatalogPrincipal;
import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.Errors;
import com.catalog.config.AppProperties;
import com.catalog.identity.TokenHasher;
import com.catalog.mail.EmailKind;
import com.catalog.mail.MailService;
import com.catalog.mail.MailTemplates;

@Service
public class OrderPaymentService {

    private final SaleOrderRepository orders;
    private final DeliveryRepository deliveries;
    private final OrderWriter orderWriter;
    private final OrderCancellationService cancellation;
    private final TokenHasher tokenHasher;
    private final MailService mail;
    private final MailTemplates mailTemplates;
    private final AppProperties properties;
    private final ReferenceSequences references;
    private final ApplicationLogService applicationLogs;

    public OrderPaymentService(
            SaleOrderRepository orders,
            DeliveryRepository deliveries,
            OrderWriter orderWriter,
            OrderCancellationService cancellation,
            TokenHasher tokenHasher,
            MailService mail,
            MailTemplates mailTemplates,
            AppProperties properties,
            ReferenceSequences references,
            ApplicationLogService applicationLogs) {
        this.orders = orders;
        this.deliveries = deliveries;
        this.orderWriter = orderWriter;
        this.cancellation = cancellation;
        this.tokenHasher = tokenHasher;
        this.mail = mail;
        this.mailTemplates = mailTemplates;
        this.properties = properties;
        this.references = references;
        this.applicationLogs = applicationLogs;
    }

    public record PaidOrder(SaleOrder order, String accessToken) {
    }

    /**
     * Places the PREORDER and returns the plaintext order-access token once
     * so the shopper can open paid detail at {@code /orders/:token}.
     */
    @Transactional
    public PaidOrder pay(SaleOrder order) {
        if (order.getStatus() != SaleOrderStatus.PREORDER) {
            throw Errors.conflict(ErrorCode.CANCEL_NOT_ALLOWED, "Order is not a preorder.");
        }
        if (order.getExpiresAt() != null && order.getExpiresAt().isBefore(Instant.now())) {
            cancellation.hardDeletePreorder(order);
            throw Errors.of(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.EXPIRED, "Preorder expired.");
        }
        for (SaleOrderLine line : order.getLines()) {
            if (!line.getProduct().isPublished()) {
                throw Errors.of(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.PRODUCT_HIDDEN, "Product unavailable.");
            }
        }
        order.setStatus(SaleOrderStatus.PLACED);
        order.setExpiresAt(null);
        String accessSecret = tokenHasher.newSecret();
        order.setOrderAccessTokenHash(tokenHasher.hash(accessSecret));
        order.setUnpaidTokenHash(null);

        Delivery delivery = new Delivery();
        delivery.setSaleOrder(order);
        delivery.setReference(references.nextDeliveryReference());
        delivery.setStatus("PENDING");
        delivery.setAddressFullName(order.getAddressFullName());
        delivery.setAddressLine1(order.getAddressLine1());
        delivery.setAddressLine2(order.getAddressLine2());
        delivery.setAddressCity(order.getAddressCity());
        delivery.setAddressPostalCode(order.getAddressPostalCode());
        delivery.setAddressCountry(order.getAddressCountry());
        deliveries.save(delivery);
        orderWriter.recordDeliveryEvent(delivery, "PENDING", null);
        orderWriter.recordEvent(order, SaleOrderStatus.PLACED.name(), null);
        orders.save(order);

        String accessUrl = properties.publicBaseUrl() + "/orders/" + accessSecret;
        mail.sendQuietly(
                order.getShopperEmail(),
                EmailKind.ORDER_PLACED,
                mailTemplates.orderPlaced(order.getReference(), accessUrl),
                order.getReference());
        CatalogPrincipal principal = SecurityHelper.optionalPrincipal();
        if (principal != null) {
            applicationLogs.recordAudit(
                    ApplicationLogActorKind.ACCOUNT,
                    principal.accountId(),
                    ApplicationLogAction.ORDER_PAID,
                    ApplicationLogResources.ORDER,
                    order.getId(),
                    "Paid order " + order.getReference() + ".");
        } else {
            applicationLogs.recordAudit(
                    ApplicationLogActorKind.GUEST,
                    null,
                    ApplicationLogAction.ORDER_PAID,
                    ApplicationLogResources.ORDER,
                    order.getId(),
                    "Paid order " + order.getReference() + ".");
        }
        return new PaidOrder(order, accessSecret);
    }
}
