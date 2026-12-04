package com.catalog.config;

import java.util.Arrays;
import java.util.List;

final class CorsOrigins {

    private CorsOrigins() {
    }

    static List<String> credentialOrigins(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .filter(origin -> !"*".equals(origin))
                .toList();
    }
}
