package com.catalog.supplier;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class ProductSupplierId implements Serializable {

    @Column(name = "product_id")
    private UUID productId;

    @Column(name = "supplier_id")
    private UUID supplierId;

    public ProductSupplierId() {
    }

    public ProductSupplierId(UUID productId, UUID supplierId) {
        this.productId = productId;
        this.supplierId = supplierId;
    }

    public UUID getProductId() {
        return productId;
    }

    public UUID getSupplierId() {
        return supplierId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ProductSupplierId that)) {
            return false;
        }
        return Objects.equals(productId, that.productId) && Objects.equals(supplierId, that.supplierId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(productId, supplierId);
    }
}
