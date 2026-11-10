package com.catalog.staff;

import java.util.List;
import java.util.UUID;

public final class StaffHomepageDto {

    private StaffHomepageDto() {
    }

    public record PatchRequest(int version, String selectionsDescription) {
    }

    public record CarouselOrderRequest(List<UUID> itemIds) {
    }

    public record SelectionsRequest(int version, List<UUID> productIds) {
    }

    public record PatchCarouselRequest(String href) {
    }
}
