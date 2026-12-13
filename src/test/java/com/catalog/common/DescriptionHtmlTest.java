package com.catalog.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DescriptionHtmlTest {

    @Test
    void dropsScriptsAndKeepsParagraphs() {
        String cleaned = DescriptionHtml.sanitize("<p>Safe</p><script>alert(1)</script><p onclick=\"x\">Also</p>");
        assertThat(cleaned).contains("<p>Safe</p>");
        assertThat(cleaned).contains("<p>Also</p>");
        assertThat(cleaned).doesNotContain("script");
        assertThat(cleaned).doesNotContain("onclick");
    }

    @Test
    void dropsJavascriptHref() {
        String cleaned = DescriptionHtml.sanitize("<p><a href=\"javascript:alert(1)\">x</a></p>");
        assertThat(cleaned).doesNotContain("javascript");
        assertThat(cleaned).contains("<p>");
    }
}
