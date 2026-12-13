package com.catalog.cart;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class CartDto {

    private CartDto() {
    }

    public record GuestLineInput(UUID productId, int quantity) {
    }

    public record CartLineResponse(
            UUID productId,
            int quantity,
            String name,
            String brand,
            BigDecimal priceTtc,
            BigDecimal vatPercentage,
            String imageUrl,
            Integer stockQuantity,
            boolean selectable) {
    }

    public record CartAdjustment(UUID productId, String type, int requestedQuantity, int resultingQuantity) {
    }

    public record CartResponse(int itemCount, int version, List<CartLineResponse> lines, List<CartAdjustment> adjustments) {
    }

    public record ValidateRequest(List<GuestLineInput> lines) {
    }

    public record ValidateResponse(List<CartLineResponse> lines, List<CartAdjustment> adjustments) {
    }

    public record AddLineRequest(UUID productId, int quantity) {
    }

    public record PatchLineRequest(int quantity) {
    }

    public record MergeRequest(List<GuestLineInput> lines) {
    }
}
