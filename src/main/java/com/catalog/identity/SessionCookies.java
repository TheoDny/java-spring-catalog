package com.catalog.identity;

import java.util.Locale;

/** Session cookie SameSite values for same-origin vs cross-site SPA deploys. */
public final class SessionCookies {

    private SessionCookies() {
    }

    /**
     * Default Lax (same-site SPA+API, including localhost). Use None only with Secure
     * when the SPA origin is a different site than the API.
     */
    public static String sameSite(String raw, boolean secure) {
        String value = raw == null || raw.isBlank() ? "Lax" : raw.trim();
        String normalized = switch (value.toLowerCase(Locale.ROOT)) {
            case "lax" -> "Lax";
            case "strict" -> "Strict";
            case "none" -> "None";
            default -> throw new IllegalArgumentException("Unsupported SameSite: " + value);
        };
        if ("None".equals(normalized) && !secure) {
            throw new IllegalStateException("SameSite=None requires SESSION_COOKIE_SECURE=true.");
        }
        return normalized;
    }
}
