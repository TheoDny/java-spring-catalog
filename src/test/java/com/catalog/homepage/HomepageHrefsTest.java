package com.catalog.homepage;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class HomepageHrefsTest {

    @Test
    void acceptsCatalogQueryAndRejectsSchemesAndSlugs() {
        assertThat(HomepageHrefs.isValid("/catalog?category=audio")).isTrue();
        assertThat(HomepageHrefs.isValid("/catalog/audio")).isFalse();
        assertThat(HomepageHrefs.isValid("http://example.com")).isFalse();
        assertThat(HomepageHrefs.isValid("//cdn")).isFalse();
        assertThat(HomepageHrefs.isValid("/javascript:alert(1)")).isFalse();
        assertThat(HomepageHrefs.isValid("/catalog\\evil")).isFalse();
        assertThat(HomepageHrefs.isValid("/%2f%2fcdn")).isFalse();
    }
}
