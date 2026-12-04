package com.catalog.cart;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import com.catalog.support.AbstractPostgresIT;
import com.catalog.support.CatalogFixtures;
import com.catalog.support.CatalogFixtures.SellableProduct;
import com.catalog.support.ItClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.Cookie;

class CartIT extends AbstractPostgresIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper mapper;

    private ItClient http;
    private CatalogFixtures fixtures;

    @BeforeEach
    void client() {
        http = new ItClient(mockMvc, mapper);
        fixtures = new CatalogFixtures(http);
    }

    @Test
    void guestValidateCapsAtUnreservedStock() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.sharedPublishedProduct(admin, 2);
        JsonNode validated = http.postJson(
                "/api/v1/cart/validate",
                null,
                """
                        {"lines":[{"productId":"%s","quantity":9}]}
                        """.formatted(product.id()),
                200);
        assertThat(validated.get("lines").get(0).get("quantity").asInt()).isEqualTo(2);
        assertThat(validated.get("adjustments").get(0).get("type").asText()).isEqualTo("CAPPED");
        assertThat(validated.get("lines").get(0).get("vatPercentage").asDouble()).isPositive();
        assertThat(validated.get("lines").get(0).get("imageUrl").asText()).isNotBlank();
    }

    @Test
    void guestValidateReturnsVatPercentageAndImage() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.sharedPublishedProduct(admin, 3);
        JsonNode line = http.postJson(
                "/api/v1/cart/validate",
                null,
                """
                        {"lines":[{"productId":"%s","quantity":1}]}
                        """.formatted(product.id()),
                200).get("lines").get(0);
        assertThat(line.get("vatPercentage").asDouble()).isPositive();
        assertThat(line.get("imageUrl").asText()).isNotBlank();
        assertThat(line.get("priceTtc").decimalValue()).isPositive();
    }

    @Test
    void customerCartAddPatchDeleteAndMerge() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.sharedPublishedProduct(admin, 5);
        Cookie customer = http.register(ItClient.uniqueEmail("cart"), "Password1!");

        JsonNode added = http.postJson(
                "/api/v1/cart/lines",
                customer,
                """
                        {"productId":"%s","quantity":1}
                        """.formatted(product.id()),
                200);
        assertThat(added.get("itemCount").asInt()).isEqualTo(1);

        JsonNode patched = http.patchJson(
                "/api/v1/cart/lines/" + product.id(),
                customer,
                "{\"quantity\":2}",
                200);
        assertThat(patched.get("lines").get(0).get("quantity").asInt()).isEqualTo(2);

        JsonNode merged = http.postJson(
                "/api/v1/cart/merge",
                customer,
                """
                        {"lines":[{"productId":"%s","quantity":9}]}
                        """.formatted(product.id()),
                200);
        assertThat(merged.get("lines").get(0).get("quantity").asInt()).isEqualTo(5);

        JsonNode empty = http.deleteReturning("/api/v1/cart/lines/" + product.id(), customer, 200);
        assertThat(empty.get("itemCount").asInt()).isZero();
    }

    @Test
    void mergeReportsHiddenGuestLines() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 3);
        JsonNode staff = http.getJson("/api/v1/staff/products/" + product.id(), admin, 200);
        http.postJson(
                "/api/v1/staff/products/" + product.id() + "/unpublish",
                admin,
                """
                        {"version":%d}
                        """.formatted(staff.get("version").asInt()),
                200);
        Cookie customer = http.register(ItClient.uniqueEmail("merge-hidden"), "Password1!");
        JsonNode merged = http.postJson(
                "/api/v1/cart/merge",
                customer,
                """
                        {"lines":[{"productId":"%s","quantity":1}]}
                        """.formatted(product.id()),
                200);
        assertThat(merged.get("adjustments").get(0).get("type").asText()).isEqualTo("REMOVED_HIDDEN");
    }

    @Test
    void guestValidateReportsOutOfStockAsUnavailable() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 0);
        JsonNode validated = http.postJson(
                "/api/v1/cart/validate",
                null,
                """
                        {"lines":[{"productId":"%s","quantity":2}]}
                        """.formatted(product.id()),
                200);
        assertThat(validated.get("lines").get(0).get("selectable").asBoolean()).isFalse();
        assertThat(validated.get("adjustments").get(0).get("type").asText()).isEqualTo("REMOVED_UNAVAILABLE");
    }

    @Test
    void addLineOnEmptyStockIs422() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 0);
        Cookie customer = http.register(ItClient.uniqueEmail("oos"), "Password1!");
        JsonNode body = http.postJson(
                "/api/v1/cart/lines",
                customer,
                """
                        {"productId":"%s","quantity":1}
                        """.formatted(product.id()),
                422);
        assertThat(body.path("error").path("code").asText()).isEqualTo("OUT_OF_STOCK");
    }
}
