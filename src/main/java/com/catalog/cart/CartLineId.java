package com.catalog.cart;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class CartLineId implements Serializable {

    private UUID cartId;
    private UUID productId;

    public CartLineId() {
    }

    public CartLineId(UUID cartId, UUID productId) {
        this.cartId = cartId;
        this.productId = productId;
    }

    public UUID getCartId() {
        return cartId;
    }

    public void setCartId(UUID cartId) {
        this.cartId = cartId;
    }

    public UUID getProductId() {
        return productId;
    }

    public void setProductId(UUID productId) {
        this.productId = productId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof CartLineId that)) {
            return false;
        }
        return Objects.equals(cartId, that.cartId) && Objects.equals(productId, that.productId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(cartId, productId);
    }
}
