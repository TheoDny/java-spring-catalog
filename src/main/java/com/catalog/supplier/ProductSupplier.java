package com.catalog.supplier;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "product_suppliers")
public class ProductSupplier {

    @EmbeddedId
    private ProductSupplierId id = new ProductSupplierId();

    public ProductSupplierId getId() {
        return id;
    }

    public void setId(ProductSupplierId id) {
        this.id = id;
    }
}
