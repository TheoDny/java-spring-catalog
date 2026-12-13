package com.catalog.staff;

public final class StaffSupplierDto {

    private StaffSupplierDto() {
    }

    public record CreateRequest(String name, String description) {
    }

    public record PatchRequest(String name, String description, int version) {
    }
}
