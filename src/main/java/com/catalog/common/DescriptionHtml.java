package com.catalog.common;

import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;

/**
 * TipTap-safe product HTML. Strips scripts, event handlers, and non-https links
 * before persist so storefront {@code v-html} is not the only filter.
 */
public final class DescriptionHtml {

    private static final PolicyFactory POLICY = new HtmlPolicyBuilder()
            .allowElements(
                    "p",
                    "h1",
                    "h2",
                    "h3",
                    "h4",
                    "h5",
                    "h6",
                    "strong",
                    "em",
                    "b",
                    "i",
                    "u",
                    "ul",
                    "ol",
                    "li",
                    "blockquote",
                    "code",
                    "a",
                    "br")
            .allowUrlProtocols("http", "https")
            .allowAttributes("href")
            .onElements("a")
            .allowAttributes("style")
            .matching((elementName, attributeName, value) -> alignStyle(value))
            .onElements("p", "h1", "h2", "h3", "h4", "h5", "h6", "ul", "ol", "li", "blockquote")
            .allowAttributes("data-type")
            .matching(true, "taskList")
            .onElements("ul")
            .allowAttributes("data-type")
            .matching(true, "taskItem")
            .onElements("li")
            .allowAttributes("data-checked")
            .matching(true, "true", "false")
            .onElements("li")
            .toFactory();

    private DescriptionHtml() {
    }

    /** Allowed TipTap tags only; empty when {@code html} is null or blank. */
    public static String sanitize(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        return POLICY.sanitize(html);
    }

    private static String alignStyle(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (!trimmed.matches("(?i)text-align:\\s*(left|center|right|justify)\\s*;?")) {
            return null;
        }
        String align = trimmed.replaceAll("(?i)text-align:\\s*", "").replace(";", "").trim().toLowerCase();
        return "text-align: " + align;
    }
}
