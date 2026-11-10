package com.catalog.checkout;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.catalog.cart.CartDto;

public final class CheckoutDto {

    private CheckoutDto() {
    }

    public record AddressInput(
            String fullName,
            String line1,
            String line2,
            String city,
            String postalCode,
            String country) {
    }

    public record LineInput(UUID productId, int quantity) {
    }

    public record CheckoutRequest(
            List<LineInput> lines,
            UUID addressId,
            AddressInput address,
            String email) {
    }

    public record PreviewLine(
            UUID productId,
            String name,
            String imageUrl,
            int quantity,
            BigDecimal unitTtc,
            BigDecimal vatPercentage,
            BigDecimal lineHt,
            BigDecimal lineVat,
            BigDecimal lineTtc) {
    }

    public record PreviewResponse(
            boolean canConfirm,
            String blockReason,
            String email,
            String deliveryServiceLabel,
            BigDecimal deliveryFee,
            Map<String, Object> address,
            List<PreviewLine> lines,
            BigDecimal totalHt,
            BigDecimal totalVat,
            BigDecimal totalTtc,
            List<CartDto.CartAdjustment> adjustments) {
    }

    public record PreorderResponse(Map<String, Object> order, String unpaidToken) {
    }
}
