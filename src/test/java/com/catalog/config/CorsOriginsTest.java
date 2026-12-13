package com.catalog.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CorsOriginsTest {

    @Test
    void dropsWildcardOrigins() {
        assertThat(CorsOrigins.credentialOrigins("http://localhost:5173, * ,https://shop.example"))
                .containsExactly("http://localhost:5173", "https://shop.example");
        assertThat(CorsOrigins.credentialOrigins("*")).isEmpty();
    }
}
