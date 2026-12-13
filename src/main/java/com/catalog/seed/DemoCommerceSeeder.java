package com.catalog.seed;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.catalog.account.Address;
import com.catalog.account.AddressRepository;
import com.catalog.catalog.Product;
import com.catalog.checkout.CheckoutDto;
import com.catalog.checkout.CheckoutLineBuilder;
import com.catalog.common.ReferenceSequences;
import com.catalog.config.AppProperties;
import com.catalog.identity.Account;
import com.catalog.identity.AccountRepository;
import com.catalog.identity.AccountRole;
import com.catalog.identity.Invitation;
import com.catalog.identity.InvitationRepository;
import com.catalog.identity.InvitationStatus;
import com.catalog.identity.TokenHasher;
import com.catalog.order.CustomerOrderService;
import com.catalog.order.Delivery;
import com.catalog.order.DeliveryRepository;
import com.catalog.order.OrderPaymentService;
import com.catalog.order.OrderWriter;
import com.catalog.order.SaleOrder;
import com.catalog.order.SaleOrderStatus;
import com.catalog.order.ShopperType;
import com.catalog.restock.RestockLine;
import com.catalog.restock.RestockOrder;
import com.catalog.restock.RestockOrderRepository;
import com.catalog.restock.RestockStatus;
import com.catalog.stock.StockService;
import com.catalog.supplier.Supplier;

@Component
@ConditionalOnProperty(prefix = "app.seed", name = "demo", havingValue = "true")
class DemoCommerceSeeder {

    private static final CheckoutDto.AddressInput ADDRESS = new CheckoutDto.AddressInput(
            "Casey Customer", "12 Rue Demo", "Bat B", "Paris", "75001", "FR");

    private final AccountRepository accounts;
    private final AddressRepository addresses;
    private final PasswordEncoder passwordEncoder;
    private final InvitationRepository invitations;
    private final TokenHasher tokenHasher;
    private final RestockOrderRepository restocks;
    private final StockService stock;
    private final CheckoutLineBuilder lines;
    private final OrderWriter orders;
    private final OrderPaymentService payment;
    private final CustomerOrderService customerOrders;
    private final DeliveryRepository deliveries;
    private final ReferenceSequences references;
    private final AppProperties properties;

    DemoCommerceSeeder(
            AccountRepository accounts,
            AddressRepository addresses,
            PasswordEncoder passwordEncoder,
            InvitationRepository invitations,
            TokenHasher tokenHasher,
            RestockOrderRepository restocks,
            StockService stock,
            CheckoutLineBuilder lines,
            OrderWriter orders,
            OrderPaymentService payment,
            CustomerOrderService customerOrders,
            DeliveryRepository deliveries,
            ReferenceSequences references,
            AppProperties properties) {
        this.accounts = accounts;
        this.addresses = addresses;
        this.passwordEncoder = passwordEncoder;
        this.invitations = invitations;
        this.tokenHasher = tokenHasher;
        this.restocks = restocks;
        this.stock = stock;
        this.lines = lines;
        this.orders = orders;
        this.payment = payment;
        this.customerOrders = customerOrders;
        this.deliveries = deliveries;
        this.references = references;
        this.properties = properties;
    }

    /**
     * Seeds demo staff/customer accounts, restocks, sale orders, and a pending invitation.
     */
    void seed(DemoCatalogSeeder.CatalogData catalog) {
        String password = properties.seed().password();
        Account employee = account("employee@localhost.com", "Emil", "Employee", AccountRole.EMPLOYEE, password);
        Account manager = account("manager@localhost.com", "Morgan", "Manager", AccountRole.MANAGER, password);
        Account customer = account("customer@localhost.com", "Casey", "Customer", AccountRole.CUSTOMER, password);
        address(customer);
        invite(manager);
        seedRestocks(catalog, employee, manager);
        seedOrders(catalog, customer, employee);
    }

    private Account account(String email, String first, String last, AccountRole role, String password) {
        return accounts.findByEmailIgnoreCase(email).orElseGet(() -> {
            Account row = new Account();
            row.setEmail(email);
            row.setFirstName(first);
            row.setLastName(last);
            row.setRole(role);
            row.setPasswordHash(passwordEncoder.encode(password));
            return accounts.save(row);
        });
    }

    private void address(Account customer) {
        Address row = new Address();
        row.setAccount(customer);
        row.setFullName(ADDRESS.fullName());
        row.setLine1(ADDRESS.line1());
        row.setLine2(ADDRESS.line2());
        row.setCity(ADDRESS.city());
        row.setPostalCode(ADDRESS.postalCode());
        row.setCountry("FR");
        row.setDefaultAddress(true);
        addresses.save(row);
    }

    private void invite(Account manager) {
        Invitation invitation = new Invitation();
        invitation.setEmail("pending.staff@localhost.com");
        invitation.setRole(AccountRole.EMPLOYEE);
        invitation.setTokenHash(tokenHasher.hash(tokenHasher.newSecret()));
        invitation.setExpiresAt(Instant.now().plus(7, ChronoUnit.DAYS));
        invitation.setStatus(InvitationStatus.PENDING);
        invitation.setInvitedBy(manager);
        invitations.save(invitation);
    }

    private void seedRestocks(DemoCatalogSeeder.CatalogData catalog, Account employee, Account manager) {
        Supplier helio = catalog.suppliers().get(0);
        Supplier atlas = catalog.suppliers().get(1);
        Supplier nord = catalog.suppliers().get(2);
        Product p1 = catalog.products().get("DEMO-001");
        Product p10 = catalog.products().get("DEMO-010");
        Product p16 = catalog.products().get("DEMO-016");
        Product p22 = catalog.products().get("DEMO-022");
        restock(RestockStatus.DRAFT, atlas, employee, null, null, line(p1, 4, null, "Need more Pulse"));
        restock(RestockStatus.SENT, helio, employee, employee, null, line(p10, 6, null, null));
        RestockOrder accepted = restock(
                RestockStatus.ACCEPTED, nord, employee, employee, manager, line(p16, 5, 5, "Full delivery"));
        stock.acceptRestock(p16, 5, accepted.getReference(), manager);
        restock(RestockStatus.REFUSED, helio, employee, employee, manager, line(p22, 8, 0, "Wrong SKU"));
        RestockOrder partial = restock(
                RestockStatus.PARTIALLY_ACCEPTED, atlas, employee, employee, manager, line(p1, 6, 2, "Short ship"));
        stock.acceptRestock(p1, 2, partial.getReference(), manager);
    }

    private RestockOrder restock(
            RestockStatus status,
            Supplier supplier,
            Account createdBy,
            Account sentBy,
            Account decidedBy,
            RestockLine line) {
        RestockOrder order = new RestockOrder();
        order.setReference(references.nextRestockReference());
        order.setSupplier(supplier);
        order.setSupplierName(supplier.getName());
        order.setStatus(status);
        order.setCreatedBy(createdBy);
        order.setSentBy(sentBy);
        order.setDecidedBy(decidedBy);
        if (sentBy != null) {
            order.setSentAt(Instant.now().minus(2, ChronoUnit.DAYS));
        }
        if (decidedBy != null) {
            order.setDecidedAt(Instant.now().minus(1, ChronoUnit.DAYS));
        }
        line.setRestockOrder(order);
        line.setSortOrder((short) 0);
        order.getLines().add(line);
        return restocks.save(order);
    }

    private static RestockLine line(Product product, int ordered, Integer accepted, String comment) {
        RestockLine line = new RestockLine();
        line.setProduct(product);
        line.setSku(product.getSku());
        line.setName(product.getName());
        line.setOrderedQuantity(ordered);
        line.setAcceptedQuantity(accepted);
        line.setComment(comment);
        return line;
    }

    private void seedOrders(DemoCatalogSeeder.CatalogData catalog, Account customer, Account employee) {
        Product pulse = catalog.products().get("DEMO-001");
        Product boom = catalog.products().get("DEMO-007");
        Product frame = catalog.products().get("DEMO-013");
        Product kettle = catalog.products().get("DEMO-022");
        advance(pay(customerOrder(customer, pulse, 1)), SaleOrderStatus.DELIVERED, employee);
        advance(pay(customerOrder(customer, boom, 1)), SaleOrderStatus.SHIPPED, employee);
        advance(pay(customerOrder(customer, kettle, 2)), SaleOrderStatus.PREPARING, employee);
        SaleOrder placed = pay(customerOrder(customer, frame, 1));
        customerOrders.cancelPlaced(placed, employee, "Customer changed mind");
        pay(guestOrder("placed.guest@localhost.com", boom, 1));
        customerOrder(customer, pulse, 1);
        guestOrder("guest@localhost.com", kettle, 1);
    }

    private SaleOrder customerOrder(Account customer, Product product, int quantity) {
        return orders.createPreorder(
                ShopperType.CUSTOMER,
                customer,
                customer.getEmail(),
                ADDRESS,
                preview(product, quantity),
                tokenHasher.hash(tokenHasher.newSecret()));
    }

    private SaleOrder guestOrder(String email, Product product, int quantity) {
        return orders.createPreorder(
                ShopperType.GUEST,
                null,
                email,
                ADDRESS,
                preview(product, quantity),
                tokenHasher.hash(tokenHasher.newSecret()));
    }

    private List<CheckoutDto.PreviewLine> preview(Product product, int quantity) {
        return lines.build(List.of(new CheckoutDto.LineInput(product.getId(), quantity)), true).lines();
    }

    private SaleOrder pay(SaleOrder order) {
        return payment.pay(order).order();
    }

    private void advance(SaleOrder order, SaleOrderStatus target, Account actor) {
        Delivery delivery = deliveries.findBySaleOrderId(order.getId()).orElseThrow();
        Instant now = Instant.now();
        order.setStatus(SaleOrderStatus.PREPARING);
        delivery.setStatus("PREPARING");
        delivery.setPreparingBy(actor);
        delivery.setPreparingAt(now);
        orders.recordDeliveryEvent(delivery, "PREPARING", actor);
        orders.recordEvent(order, SaleOrderStatus.PREPARING.name(), actor);
        if (target == SaleOrderStatus.PREPARING) {
            return;
        }
        order.setStatus(SaleOrderStatus.SHIPPED);
        delivery.setStatus("IN_TRANSIT");
        delivery.setDispatchedBy(actor);
        delivery.setDispatchedAt(now);
        orders.recordDeliveryEvent(delivery, "IN_TRANSIT", actor);
        orders.recordEvent(order, SaleOrderStatus.SHIPPED.name(), actor);
        if (target == SaleOrderStatus.SHIPPED) {
            return;
        }
        order.setStatus(SaleOrderStatus.DELIVERED);
        delivery.setStatus("DELIVERED");
        delivery.setDeliveredBy(actor);
        delivery.setDeliveredAt(now);
        orders.recordDeliveryEvent(delivery, "DELIVERED", actor);
        orders.recordEvent(order, SaleOrderStatus.DELIVERED.name(), actor);
    }
}
