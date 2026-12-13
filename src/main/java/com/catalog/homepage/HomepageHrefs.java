package com.catalog.homepage;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/** Internal homepage carousel/hero paths; matches the Vue `isValidHomepageHref` rules. */
public final class HomepageHrefs {

    private HomepageHrefs() {
    }

    /** True when `href` is a root-relative app path, not a scheme, slug catalog URL, or encoded `//`. */
    public static boolean isValid(String href) {
        if (href == null) {
            return false;
        }
        String value = href.trim();
        if (!value.startsWith("/") || value.startsWith("//") || value.startsWith("#") || value.contains("\\")) {
            return false;
        }
        String decoded;
        try {
            decoded = URLDecoder.decode(value, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            return false;
        }
        if (decoded.startsWith("//") || decoded.contains("\\") || decoded.contains(":")) {
            return false;
        }
        return !decoded.matches("^/catalog/[^?]+");
    }
}
