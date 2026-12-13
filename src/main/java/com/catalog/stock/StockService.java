package com.catalog.stock;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.catalog.Product;
import com.catalog.catalog.ProductRepository;
import com.catalog.common.error.Errors;
import com.catalog.identity.Account;

@Service
public class StockService {

    private final ProductRepository products;
    private final StockMovementRepository movements;

    public StockService(ProductRepository products, StockMovementRepository movements) {
        this.products = products;
        this.movements = movements;
    }

    @Transactional
    public void reserve(Product product, int quantity, String saleOrderReference) {
        apply(product, -quantity, StockMovementReason.SALE_RESERVED, saleOrderReference, null, null);
    }

    @Transactional
    public void releasePreorder(Product product, int quantity, String saleOrderReference) {
        apply(product, quantity, StockMovementReason.PREORDER_RELEASED, saleOrderReference, null, null);
    }

    @Transactional
    public void releaseCancelledSale(Product product, int quantity, String saleOrderReference) {
        apply(product, quantity, StockMovementReason.SALE_CANCELLED_RELEASE, saleOrderReference, null, null);
    }

    @Transactional
    public void acceptRestock(Product product, int quantity, String restockReference, Account actor) {
        apply(product, quantity, StockMovementReason.RESTOCK_ACCEPTED, null, restockReference, actor);
    }

    private void apply(
            Product product,
            int delta,
            StockMovementReason reason,
            String saleRef,
            String restockRef,
            Account actor) {
        Product managed = products.findById(product.getId()).orElseThrow(Errors::notFound);
        int next = managed.getStockQuantity() + delta;
        if (next < 0) {
            throw Errors.validation("Insufficient stock.");
        }
        managed.setStockQuantity(next);
        StockMovement movement = new StockMovement();
        movement.setProduct(managed);
        movement.setProductName(managed.getName());
        movement.setSku(managed.getSku());
        movement.setDelta(delta);
        movement.setResultingQuantity(next);
        movement.setReason(reason);
        movement.setSaleOrderReference(saleRef);
        movement.setRestockReference(restockRef);
        movement.setActor(actor);
        movements.save(movement);
    }
}
