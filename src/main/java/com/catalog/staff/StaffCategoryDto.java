package com.catalog.staff;

import java.util.UUID;

public final class StaffCategoryDto {

    private StaffCategoryDto() {
    }

    public record CreateRequest(UUID parentId, String name, String description) {
    }

    public record PatchRequest(String name, String description, int version) {
    }
}
