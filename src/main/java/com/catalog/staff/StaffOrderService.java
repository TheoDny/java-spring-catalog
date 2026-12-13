package com.catalog.staff;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.audit.ApplicationLogAction;
import com.catalog.audit.ApplicationLogResources;
import com.catalog.audit.ApplicationLogService;
import com.catalog.common.SecurityHelper;
import com.catalog.common.api.PageResponse;
import com.catalog.common.api.Pagination;
import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.Errors;
import com.catalog.identity.Account;
import com.catalog.identity.AccountRepository;
import com.catalog.config.AppProperties;
import com.catalog.mail.EmailKind;
import com.catalog.mail.MailService;
import com.catalog.mail.MailTemplates;
import com.catalog.order.CustomerOrderService;
import com.catalog.order.Delivery;
import com.catalog.order.DeliveryRepository;
import com.catalog.order.OrderCancellationService;
import com.catalog.order.OrderViewService;
import com.catalog.order.OrderWriter;
import com.catalog.order.SaleOrder;
import com.catalog.order.SaleOrderRepository;
import com.catalog.order.SaleOrderStatus;

@Service
public class StaffOrderService {

    private static final int PAGE_SIZE = 50;

    private final SaleOrderRepository orders;
    private final AccountRepository accounts;
    private final OrderViewService views;
    private final DeliveryRepository deliveries;
    private final OrderWriter orderWriter;
    private final CustomerOrderService customerOrders;
    private final OrderCancellationService cancellation;
    private final MailService mail;
    private final MailTemplates mailTemplates;
    private final AppProperties properties;
    private final ApplicationLogService applicationLogs;

    public StaffOrderService(
            SaleOrderRepository orders,
            AccountRepository accounts,
            OrderViewService views,
            DeliveryRepository deliveries,
            OrderWriter orderWriter,
            CustomerOrderService customerOrders,
            OrderCancellationService cancellation,
            MailService mail,
            MailTemplates mailTemplates,
            AppProperties properties,
            ApplicationLogService applicationLogs) {
        this.orders = orders;
        this.accounts = accounts;
        this.views = views;
        this.deliveries = deliveries;
        this.orderWriter = orderWriter;
        this.customerOrders = customerOrders;
        this.cancellation = cancellation;
        this.mail = mail;
        this.mailTemplates = mailTemplates;
        this.properties = properties;
        this.applicationLogs = applicationLogs;
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> list(int page, String q, String status) {
        SecurityHelper.requireEmployeePlus();
        Page<SaleOrder> result = Pagination.load(page, PAGE_SIZE, Sort.by(Sort.Direction.DESC, "createdAt"), pageable -> orders.findAll(
                (root, query, cb) -> {
                    var predicates = cb.conjunction();
                    if (status != null && !status.isBlank()) {
                        predicates = cb.and(predicates, cb.equal(root.get("status"), SaleOrderStatus.valueOf(status)));
                    }
                    if (q != null && !q.isBlank()) {
                        String pattern = "%" + q.toLowerCase() + "%";
                        predicates = cb.and(predicates, cb.or(
                                cb.like(cb.lower(root.get("reference")), pattern),
                                cb.like(cb.lower(root.get("shopperEmail")), pattern)));
                    }
                    return predicates;
                },
                pageable));
        return Pagination.of(page, PAGE_SIZE, result.getTotalElements(), result.getContent().stream().map(views::listItem).toList());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(UUID orderId) {
        SecurityHelper.requireEmployeePlus();
        Account viewer = accounts.findById(SecurityHelper.requirePrincipal().accountId()).orElseThrow(Errors::notFound);
        SaleOrder order = orders.findFetchedById(orderId).orElseThrow(Errors::notFound);
        return views.staffDetail(order, viewer);
    }

    @Transactional
    public Map<String, Object> startPreparation(UUID orderId) {
        return transition(orderId, SaleOrderStatus.PLACED, SaleOrderStatus.PREPARING, "PREPARING", EmailKind.ORDER_PREPARING);
    }

    @Transactional
    public Map<String, Object> dispatch(UUID orderId) {
        return transition(orderId, SaleOrderStatus.PREPARING, SaleOrderStatus.SHIPPED, "IN_TRANSIT", EmailKind.ORDER_SHIPPED);
    }

    @Transactional
    public Map<String, Object> markDelivered(UUID orderId) {
        SecurityHelper.requireEmployeePlus();
        Account actor = accounts.findById(SecurityHelper.requirePrincipal().accountId()).orElseThrow(Errors::notFound);
        SaleOrder order = orders.findFetchedById(orderId).orElseThrow(Errors::notFound);
        requireStatus(order, SaleOrderStatus.SHIPPED);
        order.setStatus(SaleOrderStatus.DELIVERED);
        Delivery delivery = deliveries.findBySaleOrderId(order.getId()).orElseThrow(Errors::notFound);
        delivery.setStatus("DELIVERED");
        delivery.setDeliveredBy(actor);
        delivery.setDeliveredAt(Instant.now());
        orderWriter.recordDeliveryEvent(delivery, "DELIVERED", actor);
        orderWriter.recordEvent(order, SaleOrderStatus.DELIVERED.name(), actor);
        mail.sendQuietly(
                order.getShopperEmail(),
                EmailKind.ORDER_DELIVERED,
                mailTemplates.orderDelivered(order.getReference(), properties.publicBaseUrl()),
                order.getReference());
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.ORDER_MARKED_DELIVERED,
                ApplicationLogResources.ORDER,
                order.getId(),
                "Marked order " + order.getReference() + " delivered.");
        return views.staffDetail(order, actor);
    }

    @Transactional
    public Map<String, Object> cancelPlaced(UUID orderId, StaffOrderDto.CancelRequest request) {
        SecurityHelper.requireEmployeePlus();
        if (request.motive() == null || request.motive().isBlank() || request.motive().length() > 280) {
            throw Errors.validation("Motive required.");
        }
        Account actor = accounts.findById(SecurityHelper.requirePrincipal().accountId()).orElseThrow(Errors::notFound);
        SaleOrder order = orders.findFetchedById(orderId).orElseThrow(Errors::notFound);
        requireStatus(order, SaleOrderStatus.PLACED);
        customerOrders.cancelPlaced(order, actor, request.motive());
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.ORDER_CANCELLED,
                ApplicationLogResources.ORDER,
                order.getId(),
                "Cancelled paid order " + order.getReference() + ".");
        return views.staffDetail(order, actor);
    }

    @Transactional
    public Map<String, Object> cancelPreorder(UUID orderId, StaffOrderDto.CancelRequest request) {
        SecurityHelper.requireAdmin();
        if (request.motive() == null || request.motive().isBlank()) {
            throw Errors.validation("Motive required.");
        }
        SaleOrder order = orders.findFetchedById(orderId).orElseThrow(Errors::notFound);
        if (order.getStatus() != SaleOrderStatus.PREORDER) {
            throw Errors.conflict(ErrorCode.CANCEL_NOT_ALLOWED, "Not a preorder.");
        }
        UUID deletedId = order.getId();
        String reference = order.getReference();
        cancellation.hardDeletePreorder(order);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.ORDER_CANCELLED,
                ApplicationLogResources.ORDER,
                deletedId,
                "Cancelled PREORDER " + reference + ".");
        return Map.of("deleted", true);
    }

    private Map<String, Object> transition(
            UUID orderId,
            SaleOrderStatus from,
            SaleOrderStatus to,
            String deliveryStatus,
            EmailKind emailKind) {
        SecurityHelper.requireEmployeePlus();
        Account actor = accounts.findById(SecurityHelper.requirePrincipal().accountId()).orElseThrow(Errors::notFound);
        SaleOrder order = orders.findFetchedById(orderId).orElseThrow(Errors::notFound);
        requireStatus(order, from);
        order.setStatus(to);
        Delivery delivery = deliveries.findBySaleOrderId(order.getId()).orElseThrow(Errors::notFound);
        delivery.setStatus(deliveryStatus);
        if (to == SaleOrderStatus.PREPARING) {
            delivery.setPreparingBy(actor);
            delivery.setPreparingAt(Instant.now());
        }
        if (to == SaleOrderStatus.SHIPPED) {
            delivery.setDispatchedBy(actor);
            delivery.setDispatchedAt(Instant.now());
        }
        orderWriter.recordDeliveryEvent(delivery, deliveryStatus, actor);
        orderWriter.recordEvent(order, to.name(), actor);
        if (emailKind == EmailKind.ORDER_PREPARING) {
            mail.sendQuietly(
                    order.getShopperEmail(),
                    emailKind,
                    mailTemplates.orderPreparing(order.getReference(), properties.publicBaseUrl()),
                    order.getReference());
        } else {
            mail.sendQuietly(
                    order.getShopperEmail(),
                    emailKind,
                    mailTemplates.orderShipped(order.getReference(), properties.publicBaseUrl()),
                    order.getReference());
        }
        ApplicationLogAction action = to == SaleOrderStatus.PREPARING
                ? ApplicationLogAction.ORDER_PREPARATION_STARTED
                : ApplicationLogAction.ORDER_DISPATCHED;
        applicationLogs.recordCurrentActorAudit(
                action,
                ApplicationLogResources.ORDER,
                order.getId(),
                to == SaleOrderStatus.PREPARING
                        ? "Started preparation for " + order.getReference() + "."
                        : "Dispatched order " + order.getReference() + ".");
        return views.staffDetail(order, actor);
    }

    private static void requireStatus(SaleOrder order, SaleOrderStatus expected) {
        if (order.getStatus() != expected) {
            throw Errors.conflict(ErrorCode.CANCEL_NOT_ALLOWED, "Wrong status.");
        }
    }
}
