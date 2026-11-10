package com.catalog.staff;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class StaffVatDto {

    private StaffVatDto() {
    }

    public record VatItem(UUID id, String name, BigDecimal percentage, boolean active, boolean inUse, int version) {
    }

    public record VatListResponse(List<VatItem> items) {
    }

    public record CreateVatRequest(String name, BigDecimal percentage) {
    }

    public record PatchVatRequest(String name, int version) {
    }
}
