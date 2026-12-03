package com.catalog.homepage;

import java.util.Map;

/** JSON maps for public `GET /home` and staff homepage snapshots. */
public final class HomepagePayloads {

    private HomepagePayloads() {
    }

    /** Empty-carousel hero; blank strings when settings are missing. */
    public static Map<String, Object> hero(HomepageSettings row) {
        if (row == null) {
            return Map.of("kicker", "", "title", "", "ctaLabel", "", "ctaHref", "/catalog");
        }
        return Map.of(
                "kicker", row.getHeroKicker(),
                "title", row.getHeroTitle(),
                "ctaLabel", row.getHeroCtaLabel(),
                "ctaHref", row.getHeroCtaHref());
    }

    public static Map<String, Object> publicCarouselItem(HomepageCarouselItem item, String imageUrl) {
        return Map.of(
                "id", item.getId(),
                "imageUrl", imageUrl,
                "href", item.getHref(),
                "kicker", item.getKicker(),
                "title", item.getTitle(),
                "ctaLabel", item.getCtaLabel());
    }

    public static Map<String, Object> staffCarouselItem(HomepageCarouselItem item, String imageUrl) {
        return Map.of(
                "id", item.getId(),
                "sortOrder", item.getSortOrder(),
                "imageUrl", imageUrl,
                "href", item.getHref(),
                "kicker", item.getKicker(),
                "title", item.getTitle(),
                "ctaLabel", item.getCtaLabel());
    }
}
