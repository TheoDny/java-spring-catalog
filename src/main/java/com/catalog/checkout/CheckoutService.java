package com.catalog.checkout;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.audit.ApplicationLogAction;
import com.catalog.audit.ApplicationLogActorKind;
import com.catalog.audit.ApplicationLogResources;
import com.catalog.audit.ApplicationLogService;
import com.catalog.account.Address;
import com.catalog.account.AddressRepository;
import com.catalog.cart.CartDto;
import com.catalog.cart.CartRepository;
import com.catalog.checkout.CheckoutLineBuilder.BuiltLines;
import com.catalog.common.Emails;
import com.catalog.common.SecurityHelper;
import com.catalog.common.SlidingWindowRateLimiter;
import com.catalog.common.error.ApiException;
import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.Errors;
import com.catalog.identity.Account;
import com.catalog.identity.AccountRepository;
import com.catalog.identity.AccountRole;
import com.catalog.config.AppProperties;
import com.catalog.identity.CatalogPrincipal;
import com.catalog.identity.TokenHasher;
import com.catalog.mail.EmailKind;
import com.catalog.mail.MailService;
import com.catalog.mail.MailTemplates;
import com.catalog.order.OrderWriter;
import com.catalog.order.SaleOrder;
import com.catalog.order.SaleOrderRepository;
import com.catalog.order.ShopperType;
import com.catalog.order.OrderCancellationService;
import com.catalog.order.OrderViewService;

@Service
public class CheckoutService {

    static final int CUSTOMER_UNPAID_PREORDER_LIMIT = 3;

    private final CheckoutLineBuilder lineBuilder;
    private final AddressRepository addresses;
    private final AccountRepository accounts;
    private final SaleOrderRepository orders;
    private final OrderWriter orderWriter;
    private final TokenHasher tokenHasher;
    private final OrderViewService orderViews;
    private final CartRepository carts;
    private final OrderCancellationService cancellation;
    private final MailService mail;
    private final MailTemplates mailTemplates;
    private final AppProperties properties;
    private final SlidingWindowRateLimiter rateLimiter;
    private final ApplicationLogService applicationLogs;

    public CheckoutService(
            CheckoutLineBuilder lineBuilder,
            AddressRepository addresses,
            AccountRepository accounts,
            SaleOrderRepository orders,
            OrderWriter orderWriter,
            TokenHasher tokenHasher,
            OrderViewService orderViews,
            CartRepository carts,
            OrderCancellationService cancellation,
            MailService mail,
            MailTemplates mailTemplates,
            AppProperties properties,
            SlidingWindowRateLimiter rateLimiter,
            ApplicationLogService applicationLogs) {
        this.lineBuilder = lineBuilder;
        this.addresses = addresses;
        this.accounts = accounts;
        this.orders = orders;
        this.orderWriter = orderWriter;
        this.tokenHasher = tokenHasher;
        this.orderViews = orderViews;
        this.carts = carts;
        this.cancellation = cancellation;
        this.mail = mail;
        this.mailTemplates = mailTemplates;
        this.properties = properties;
        this.rateLimiter = rateLimiter;
        this.applicationLogs = applicationLogs;
    }

    @Transactional(readOnly = true)
    public CheckoutDto.PreviewResponse preview(CheckoutDto.CheckoutRequest request) {
        CatalogPrincipal principal = SecurityHelper.optionalPrincipal();
        if (principal != null && principal.isEmployeePlus()) {
            return blockedStaffPreview();
        }
        ResolvedCheckout resolved = resolve(request, principal);
        BuiltLines built = lineBuilder.build(request.lines(), false);
        if (!built.adjustments().isEmpty()) {
            throw Errors.of(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCode.STOCK_INSUFFICIENT,
                    "Stock validation failed.",
                    Map.of("adjustments", built.adjustments()));
        }
        return toPreview(true, null, resolved, built);
    }

    @Transactional
    public CheckoutDto.PreorderResponse createPreorder(CheckoutDto.CheckoutRequest request) {
        CatalogPrincipal principal = SecurityHelper.optionalPrincipal();
        if (principal != null && principal.isEmployeePlus()) {
            throw Errors.of(HttpStatus.FORBIDDEN, ErrorCode.STAFF_CANNOT_ORDER, "Staff cannot create customer orders.");
        }
        ResolvedCheckout resolved = resolve(request, principal);

        if (resolved.shopperType() == ShopperType.GUEST) {
            Account existing = accounts.findByEmailIgnoreCase(resolved.email()).orElse(null);
            if (existing != null) {
                if (existing.getRole() == AccountRole.CUSTOMER) {
                    throw Errors.conflict(ErrorCode.EMAIL_IS_CUSTOMER, "Login required.");
                }
                throw Errors.conflict(ErrorCode.EMAIL_IS_STAFF, "Email belongs to staff.");
            }
            rateLimiter.check("guest-preorder:" + resolved.email().toLowerCase(), 5, Duration.ofMinutes(15));
            orders.findGuestPreorderByEmail(resolved.email()).ifPresent(this::deletePreorder);
        } else {
            List<SaleOrder> unpaid = orders.findCustomerPreorders(resolved.customer().getId());
            if (unpaid.size() >= CUSTOMER_UNPAID_PREORDER_LIMIT) {
                throw preorderLimit(CUSTOMER_UNPAID_PREORDER_LIMIT, unpaid);
            }
        }

        BuiltLines built = lineBuilder.build(request.lines(), true);

        String unpaidSecret = null;
        byte[] unpaidHash = null;
        if (resolved.shopperType() == ShopperType.GUEST) {
            unpaidSecret = tokenHasher.newSecret();
            unpaidHash = tokenHasher.hash(unpaidSecret);
        }

        SaleOrder order = orderWriter.createPreorder(
                resolved.shopperType(),
                resolved.customer(),
                resolved.email(),
                resolved.address(),
                built.lines(),
                unpaidHash);

        if (resolved.customer() != null) {
            carts.findFetchedByAccountId(resolved.customer().getId()).ifPresent(cart -> {
                for (CheckoutDto.PreviewLine line : built.lines()) {
                    cart.getLines().removeIf(cl -> cl.getProductId().equals(line.productId()));
                }
            });
        }

        sendPreorderCreatedMail(order, unpaidSecret);
        if (resolved.customer() != null) {
            applicationLogs.recordAudit(
                    ApplicationLogActorKind.ACCOUNT,
                    resolved.customer().getId(),
                    ApplicationLogAction.PREORDER_CREATED,
                    ApplicationLogResources.ORDER,
                    order.getId(),
                    "Created PREORDER " + order.getReference() + ".");
        } else {
            applicationLogs.recordAudit(
                    ApplicationLogActorKind.GUEST,
                    null,
                    ApplicationLogAction.PREORDER_CREATED,
                    ApplicationLogResources.ORDER,
                    order.getId(),
                    "Created PREORDER " + order.getReference() + ".");
        }

        Map<String, Object> body = orderViews.shopperDetail(order, resolved.customer(), true);
        return new CheckoutDto.PreorderResponse(body, unpaidSecret);
    }

    private CheckoutDto.PreviewResponse blockedStaffPreview() {
        return new CheckoutDto.PreviewResponse(
                false,
                "STAFF_CANNOT_ORDER",
                null,
                "Internal simulated delivery",
                java.math.BigDecimal.ZERO,
                Map.of(),
                List.of(),
                java.math.BigDecimal.ZERO,
                java.math.BigDecimal.ZERO,
                java.math.BigDecimal.ZERO,
                List.of());
    }

    private CheckoutDto.PreviewResponse toPreview(
            boolean canConfirm,
            String blockReason,
            ResolvedCheckout resolved,
            BuiltLines built) {
        Map<String, Object> address = addressMap(resolved.address());
        return new CheckoutDto.PreviewResponse(
                canConfirm,
                blockReason,
                resolved.email(),
                "Internal simulated delivery",
                java.math.BigDecimal.ZERO,
                address,
                built.lines(),
                built.totalHt(),
                built.totalVat(),
                built.totalTtc(),
                built.adjustments());
    }

    private ResolvedCheckout resolve(CheckoutDto.CheckoutRequest request, CatalogPrincipal principal) {
        if (principal != null && principal.isCustomer()) {
            Account customer = accounts.findById(principal.accountId()).orElseThrow(Errors::notFound);
            CheckoutDto.AddressInput address = resolveAddress(customer.getId(), request);
            return new ResolvedCheckout(ShopperType.CUSTOMER, customer, customer.getEmail(), address);
        }
        if (request.email() == null || request.email().isBlank()) {
            throw Errors.validation("Email required.");
        }
        if (!Emails.isValid(request.email())) {
            throw Errors.validation("Invalid email.");
        }
        if (request.address() == null) {
            throw Errors.validation("Address required.");
        }
        validateAddress(request.address());
        return new ResolvedCheckout(ShopperType.GUEST, null, request.email().trim(), request.address());
    }

    private CheckoutDto.AddressInput resolveAddress(UUID accountId, CheckoutDto.CheckoutRequest request) {
        if (request.addressId() != null) {
            Address address = addresses.findById(request.addressId())
                    .filter(a -> a.getAccount().getId().equals(accountId))
                    .orElseThrow(Errors::notFound);
            return new CheckoutDto.AddressInput(
                    address.getFullName(),
                    address.getLine1(),
                    address.getLine2(),
                    address.getCity(),
                    address.getPostalCode(),
                    address.getCountry());
        }
        if (request.address() == null) {
            throw Errors.validation("Address required.");
        }
        validateAddress(request.address());
        return request.address();
    }

    private static void validateAddress(CheckoutDto.AddressInput address) {
        if (address.fullName() == null
                || address.line1() == null
                || address.city() == null
                || address.postalCode() == null
                || !address.postalCode().matches("^[0-9]{5}$")
                || (address.country() != null && !"FR".equals(address.country()))) {
            throw Errors.validation("Invalid address.");
        }
    }

    private static Map<String, Object> addressMap(CheckoutDto.AddressInput address) {
        Map<String, Object> map = new HashMap<>();
        map.put("fullName", address.fullName());
        map.put("line1", address.line1());
        map.put("line2", address.line2());
        map.put("city", address.city());
        map.put("postalCode", address.postalCode());
        map.put("country", address.country() == null ? "FR" : address.country());
        return map;
    }

    private void sendPreorderCreatedMail(SaleOrder order, String unpaidSecret) {
        String payUrl;
        if (unpaidSecret != null) {
            payUrl = properties.publicBaseUrl() + "/preorders/" + unpaidSecret;
        } else {
            payUrl = properties.publicBaseUrl() + "/account/orders/" + order.getId();
        }
        mail.send(
                order.getShopperEmail(),
                EmailKind.ORDER_PREORDER,
                mailTemplates.orderPreorder(order.getReference(), payUrl),
                order.getReference());
    }

    private void deletePreorder(SaleOrder order) {
        cancellation.hardDeletePreorder(order);
    }

    private static ApiException preorderLimit(int limit, List<SaleOrder> unpaid) {
        List<Map<String, Object>> preorders = new ArrayList<>();
        Instant earliestExpiry = unpaid.get(0).getExpiresAt();
        for (SaleOrder order : unpaid) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("orderId", order.getId());
            item.put("reference", order.getReference());
            item.put("createdAt", order.getCreatedAt());
            item.put("expiresAt", order.getExpiresAt());
            preorders.add(item);
            if (order.getExpiresAt() != null
                    && (earliestExpiry == null || order.getExpiresAt().isBefore(earliestExpiry))) {
                earliestExpiry = order.getExpiresAt();
            }
        }
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("limit", limit);
        details.put("count", unpaid.size());
        details.put("expiresAt", earliestExpiry);
        details.put("preorders", preorders);
        return Errors.conflict(ErrorCode.PREORDER_LIMIT, "Unpaid preorder limit reached.", details);
    }

    private record ResolvedCheckout(
            ShopperType shopperType, Account customer, String email, CheckoutDto.AddressInput address) {
    }
}
