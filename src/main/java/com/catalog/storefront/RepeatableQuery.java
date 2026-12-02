package com.catalog.storefront;

import java.util.ArrayList;
import java.util.List;

/**
 * Flattens repeated catalog query params. Spring may bind {@code category=a&category=b}
 * as one comma-joined value, which must not be looked up as a single slug.
 */
final class RepeatableQuery {

    private RepeatableQuery() {
    }

    static List<String> tokens(String[] values) {
        if (values == null || values.length == 0) {
            return List.of();
        }
        List<String> tokens = new ArrayList<>();
        for (String value : values) {
            addTokens(tokens, value);
        }
        return tokens;
    }

    private static void addTokens(List<String> tokens, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        for (String part : value.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                tokens.add(trimmed);
            }
        }
    }
}
