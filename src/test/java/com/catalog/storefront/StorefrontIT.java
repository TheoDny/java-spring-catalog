package com.catalog.storefront;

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

class StorefrontIT extends AbstractPostgresIT {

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
    void homeAndCategoriesArePublic() throws Exception {
        JsonNode home = http.getJson("/api/v1/home", null, 200);
        assertThat(home.has("carousel")).isTrue();
        assertThat(home.has("topLevelCategories")).isTrue();
        assertThat(home.has("selections")).isTrue();
        JsonNode categories = http.getJson("/api/v1/categories", null, 200);
        assertThat(categories.has("items")).isTrue();
    }

    @Test
    void publishedProductShowsLowStockAndOmitsHighStock() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct low = fixtures.sharedPublishedProduct(admin, 3);
        SellableProduct high = fixtures.sharedPublishedProduct(admin, 6);

        JsonNode lowDetail = http.getJson("/api/v1/catalog/products/" + low.id(), null, 200);
        assertThat(lowDetail.get("name").asText()).isEqualTo(low.name());
        assertThat(lowDetail.get("stockQuantity").asInt()).isEqualTo(3);

        JsonNode highDetail = http.getJson("/api/v1/catalog/products/" + high.id(), null, 200);
        assertThat(highDetail.has("stockQuantity")).isFalse();

        JsonNode search = http.getJson("/api/v1/catalog/products?q=" + low.name(), null, 200);
        assertThat(search.get("items").toString()).contains(low.id().toString());
        http.getJson("/api/v1/catalog/products?sort=NOT_A_SORT", null, 400);
    }

    @Test
    void hiddenProductIsNotOnStorefront() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 2);
        JsonNode staff = http.getJson("/api/v1/staff/products/" + product.id(), admin, 200);
        http.postJson(
                "/api/v1/staff/products/" + product.id() + "/unpublish",
                admin,
                """
                        {"version":%d}
                        """.formatted(staff.get("version").asInt()),
                200);
        http.getJson("/api/v1/catalog/products/" + product.id(), null, 404);
    }
}
