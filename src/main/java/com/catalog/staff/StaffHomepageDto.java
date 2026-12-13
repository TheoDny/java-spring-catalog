package com.catalog.staff;

import java.util.List;
import java.util.UUID;

public final class StaffHomepageDto {

    private StaffHomepageDto() {
    }

    public record HeroCopy(String kicker, String title, String ctaLabel, String ctaHref) {
    }

    public record PatchRequest(int version, String selectionsDescription, HeroCopy hero) {
    }

    public record CarouselOrderRequest(List<UUID> itemIds) {
    }

    public record SelectionsRequest(int version, List<UUID> productIds) {
    }

    public record PatchCarouselRequest(String href, String kicker, String title, String ctaLabel) {
    }
}
