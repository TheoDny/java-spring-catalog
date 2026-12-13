package com.catalog.order;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.catalog.catalog.Product;
import com.catalog.catalog.ProductImageRepository;
import com.catalog.catalog.ProductRepository;
import com.catalog.checkout.CheckoutDto;
import com.catalog.common.MoneyMath;
import com.catalog.common.ReferenceSequences;
import com.catalog.identity.Account;
import com.catalog.stock.StockService;

@Component
public class OrderWriter {

    private static final Duration PREORDER_TTL = Duration.ofHours(24);

    private final SaleOrderRepository orders;
    private final SaleOrderEventRepository events;
    private final DeliveryEventRepository deliveryEvents;
    private final ReferenceSequences references;
    private final ProductRepository products;
    private final ProductImageRepository productImages;
    private final StockService stock;

    public OrderWriter(
            SaleOrderRepository orders,
            SaleOrderEventRepository events,
            DeliveryEventRepository deliveryEvents,
            ReferenceSequences references,
            ProductRepository products,
            ProductImageRepository productImages,
            StockService stock) {
        this.orders = orders;
        this.events = events;
        this.deliveryEvents = deliveryEvents;
        this.references = references;
        this.products = products;
        this.productImages = productImages;
        this.stock = stock;
    }

    public SaleOrder createPreorder(
            ShopperType shopperType,
            Account customer,
            String shopperEmail,
            CheckoutDto.AddressInput address,
            List<CheckoutDto.PreviewLine> lines,
            byte[] unpaidTokenHash) {
        SaleOrder order = new SaleOrder();
        order.setReference(references.nextSaleOrderReference());
        order.setShopperType(shopperType);
        order.setCustomer(customer);
        order.setShopperEmail(shopperEmail);
        order.setStatus(SaleOrderStatus.PREORDER);
        order.setExpiresAt(Instant.now().plus(PREORDER_TTL));
        order.setUnpaidTokenHash(unpaidTokenHash);
        copyAddress(order, address);
        order.setTotalHt(sum(lines, CheckoutDto.PreviewLine::lineHt));
        order.setTotalVat(sum(lines, CheckoutDto.PreviewLine::lineVat));
        order.setTotalTtc(sum(lines, CheckoutDto.PreviewLine::lineTtc));
        short sort = 0;
        List<SaleOrderLine> entities = new ArrayList<>();
        for (CheckoutDto.PreviewLine line : lines) {
            Product product = products.findById(line.productId()).orElseThrow();
            stock.reserve(product, line.quantity(), order.getReference());
            SaleOrderLine row = new SaleOrderLine();
            row.setSaleOrder(order);
            row.setSortOrder(sort++);
            row.setProduct(product);
            row.setSku(product.getSku());
            row.setName(product.getName());
            row.setBrand(product.getBrand());
            productImages.findByProductIdOrderBySortOrderAsc(product.getId()).stream()
                    .findFirst()
                    .ifPresent(pi -> row.setImage(pi.getMedia()));
            row.setQuantity(line.quantity());
            row.setUnitTtc(line.unitTtc());
            row.setVatPercentage(line.vatPercentage());
            BigDecimal unitHt = MoneyMath.lineHtFromTtc(line.unitTtc(), line.vatPercentage());
            row.setUnitHt(unitHt);
            row.setLineHt(line.lineHt());
            row.setLineVat(line.lineVat());
            row.setLineTtc(line.lineTtc());
            entities.add(row);
        }
        order.getLines().addAll(entities);
        orders.save(order);
        recordEvent(order, SaleOrderStatus.PREORDER.name(), null);
        return order;
    }

    public void recordEvent(SaleOrder order, String status, Account actor) {
        SaleOrderEvent event = new SaleOrderEvent();
        event.setSaleOrder(order);
        event.setStatus(status);
        event.setActor(actor);
        events.save(event);
    }

    public void recordDeliveryEvent(Delivery delivery, String status, Account actor) {
        DeliveryEvent event = new DeliveryEvent();
        event.setDelivery(delivery);
        event.setStatus(status);
        event.setActor(actor);
        deliveryEvents.save(event);
    }

    private static void copyAddress(SaleOrder order, CheckoutDto.AddressInput address) {
        order.setAddressFullName(address.fullName());
        order.setAddressLine1(address.line1());
        order.setAddressLine2(address.line2());
        order.setAddressCity(address.city());
        order.setAddressPostalCode(address.postalCode());
        order.setAddressCountry(address.country() == null ? "FR" : address.country());
    }

    private static BigDecimal sum(List<CheckoutDto.PreviewLine> lines, java.util.function.Function<CheckoutDto.PreviewLine, BigDecimal> fn) {
        BigDecimal total = BigDecimal.ZERO;
        for (CheckoutDto.PreviewLine line : lines) {
            total = total.add(fn.apply(line));
        }
        return MoneyMath.money(total);
    }
}
