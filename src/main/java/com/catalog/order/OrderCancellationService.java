package com.catalog.order;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.cart.Cart;
import com.catalog.cart.CartLine;
import com.catalog.cart.CartRepository;
import com.catalog.catalog.Product;
import com.catalog.identity.Account;
import com.catalog.stock.StockService;

@Service
public class OrderCancellationService {

    private final SaleOrderRepository orders;
    private final StockService stock;
    private final CartRepository carts;

    public OrderCancellationService(SaleOrderRepository orders, StockService stock, CartRepository carts) {
        this.orders = orders;
        this.stock = stock;
        this.carts = carts;
    }

    @Transactional
    public void hardDeletePreorder(SaleOrder order) {
        releaseLines(order);
        orders.delete(order);
    }

    @Transactional
    public void restoreCartFromOrder(Account customer, SaleOrder order) {
        if (customer == null) {
            return;
        }
        Cart cart = carts.findFetchedByAccountId(customer.getId()).orElseGet(() -> {
            Cart created = new Cart();
            created.setAccount(customer);
            return carts.save(created);
        });
        for (SaleOrderLine line : order.getLines()) {
            Product product = line.getProduct();
            CartLine existing = cart.getLines().stream()
                    .filter(l -> l.getProductId().equals(product.getId()))
                    .findFirst()
                    .orElse(null);
            if (existing == null) {
                CartLine row = new CartLine();
                row.setCart(cart);
                row.setProduct(product);
                row.setQuantity(line.getQuantity());
                cart.getLines().add(row);
            } else {
                existing.setQuantity(existing.getQuantity() + line.getQuantity());
            }
        }
    }

    private void releaseLines(SaleOrder order) {
        for (SaleOrderLine line : order.getLines()) {
            stock.releasePreorder(line.getProduct(), line.getQuantity(), order.getReference());
        }
    }
}
