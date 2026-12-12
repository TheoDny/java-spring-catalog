package com.catalog.order;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.cart.CartDto;
import com.catalog.cart.CartService;
import com.catalog.audit.ApplicationLogAction;
import com.catalog.audit.ApplicationLogResources;
import com.catalog.audit.ApplicationLogService;
import com.catalog.common.SecurityHelper;
import com.catalog.common.api.PageResponse;
import com.catalog.common.api.Pagination;
import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.Errors;
import com.catalog.config.AppProperties;
import com.catalog.identity.Account;
import com.catalog.identity.AccountRepository;
import com.catalog.mail.EmailKind;
import com.catalog.mail.MailService;
import com.catalog.mail.MailTemplates;
import com.catalog.stock.StockService;

@Service
public class CustomerOrderService {

    private static final int PAGE_SIZE = 20;
    private static final Set<SaleOrderStatus> CURRENT = EnumSet.of(
            SaleOrderStatus.PREORDER,
            SaleOrderStatus.PLACED,
            SaleOrderStatus.PREPARING,
            SaleOrderStatus.SHIPPED);
    private static final Set<SaleOrderStatus> PAST = EnumSet.of(SaleOrderStatus.DELIVERED, SaleOrderStatus.CANCELLED);

    private final SaleOrderRepository orders;
    private final AccountRepository accounts;
    private final OrderViewService views;
    private final OrderPaymentService payment;
    private final OrderCancellationService cancellation;
    private final CartService cartService;
    private final DeliveryRepository deliveries;
    private final StockService stock;
    private final MailService mail;
    private final MailTemplates mailTemplates;
    private final AppProperties properties;
    private final OrderWriter orderWriter;
    private final ApplicationLogService applicationLogs;

    public CustomerOrderService(
            SaleOrderRepository orders,
            AccountRepository accounts,
            OrderViewService views,
            OrderPaymentService payment,
            OrderCancellationService cancellation,
            CartService cartService,
            DeliveryRepository deliveries,
            StockService stock,
            MailService mail,
            MailTemplates mailTemplates,
            AppProperties properties,
            OrderWriter orderWriter,
            ApplicationLogService applicationLogs) {
        this.orders = orders;
        this.accounts = accounts;
        this.views = views;
        this.payment = payment;
        this.cancellation = cancellation;
        this.cartService = cartService;
        this.deliveries = deliveries;
        this.stock = stock;
        this.mail = mail;
        this.mailTemplates = mailTemplates;
        this.properties = properties;
        this.orderWriter = orderWriter;
        this.applicationLogs = applicationLogs;
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> list(String list, int page) {
        SecurityHelper.requireCustomer();
        UUID customerId = SecurityHelper.requirePrincipal().accountId();
        Set<SaleOrderStatus> statuses = "PAST".equals(list) ? PAST : CURRENT;
        if (!"PAST".equals(list) && !"CURRENT".equals(list)) {
            throw Errors.validation("Invalid list.");
        }
        Page<SaleOrder> result = Pagination.load(
                page,
                PAGE_SIZE,
                Sort.by(Sort.Direction.DESC, "createdAt"),
                p -> orders.findAll((root, query, cb) -> cb.and(
                        cb.equal(root.get("customer").get("id"), customerId),
                        root.get("status").in(statuses)), p));
        List<Map<String, Object>> items = result.getContent().stream().map(views::listItem).toList();
        return Pagination.of(page, PAGE_SIZE, result.getTotalElements(), items);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(UUID orderId) {
        SecurityHelper.requireCustomer();
        Account account = accounts.findById(SecurityHelper.requirePrincipal().accountId()).orElseThrow(Errors::notFound);
        SaleOrder order = orders.findCustomerOrder(orderId, account.getId()).orElseThrow(Errors::notFound);
        return views.shopperDetail(order, account, true);
    }

    @Transactional
    public Map<String, Object> pay(UUID orderId) {
        SecurityHelper.requireCustomer();
        Account account = accounts.findById(SecurityHelper.requirePrincipal().accountId()).orElseThrow(Errors::notFound);
        SaleOrder order = orders.findCustomerOrder(orderId, account.getId()).orElseThrow(Errors::notFound);
        OrderPaymentService.PaidOrder paid = payment.pay(order);
        return views.shopperDetail(paid.order(), account, true);
    }

    @Transactional
    public Object cancel(UUID orderId) {
        SecurityHelper.requireCustomer();
        Account account = accounts.findById(SecurityHelper.requirePrincipal().accountId()).orElseThrow(Errors::notFound);
        SaleOrder order = orders.findCustomerOrder(orderId, account.getId()).orElseThrow(Errors::notFound);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.ORDER_CANCELLED,
                ApplicationLogResources.ORDER,
                order.getId(),
                "Cancelled order " + order.getReference() + ".");
        if (order.getStatus() == SaleOrderStatus.PREORDER) {
            cancellation.restoreCartFromOrder(account, order);
            cancellation.hardDeletePreorder(order);
            CartDto.CartResponse cart = cartService.getOrCreate(account.getId());
            return Map.of("deleted", true, "cart", cart);
        }
        if (order.getStatus() != SaleOrderStatus.PLACED) {
            throw Errors.conflict(ErrorCode.CANCEL_NOT_ALLOWED, "Cancel not allowed.");
        }
        cancelPlaced(order, null, null);
        return views.shopperDetail(order, account, true);
    }

    @Transactional
    public void cancelPlaced(SaleOrder order, Account actor, String motive) {
        for (SaleOrderLine line : order.getLines()) {
            stock.releaseCancelledSale(line.getProduct(), line.getQuantity(), order.getReference());
        }
        order.setStatus(SaleOrderStatus.CANCELLED);
        if (actor != null) {
            order.setCancelledBy(actor);
            order.setCancellationMotive(motive);
        }
        deliveries.findBySaleOrderId(order.getId()).ifPresent(d -> {
            d.setStatus("CANCELLED");
            orderWriter.recordDeliveryEvent(d, "CANCELLED", actor);
        });
        orderWriter.recordEvent(order, SaleOrderStatus.CANCELLED.name(), actor);
        orders.save(order);
        mail.sendQuietly(
                order.getShopperEmail(),
                EmailKind.ORDER_CANCELLED,
                mailTemplates.orderCancelled(order.getReference(), motive, properties.publicBaseUrl()),
                order.getReference());
    }
}
