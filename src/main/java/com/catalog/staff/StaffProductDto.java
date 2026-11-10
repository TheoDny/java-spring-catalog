package com.catalog.staff;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class StaffProductDto {

    private StaffProductDto() {
    }

    public record CreateRequest(
            String sku,
            String name,
            String brand,
            BigDecimal priceTtc,
            UUID vatRateId,
            UUID categoryId,
            String descriptionHtml) {
    }

    public record PatchRequest(
            String name,
            String brand,
            BigDecimal priceTtc,
            UUID vatRateId,
            UUID categoryId,
            String descriptionHtml,
            int version) {
    }

    public record VersionRequest(int version) {
    }

    public record ReorderImagesRequest(List<UUID> imageIds) {
    }
}
