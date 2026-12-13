package com.catalog.common.api;

import java.util.List;
import java.util.Map;

/** Catalog listing: a product page plus brand facets for the current filters. */
public record CatalogPageResponse(
        int page,
        int pageCount,
        long totalItems,
        List<Map<String, Object>> items,
        Map<String, Object> facets) {
}
