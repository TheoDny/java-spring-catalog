package com.catalog.storefront;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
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
        assertThat(search.get("facets").get("brands").toString()).contains("North Field");
        http.getJson("/api/v1/catalog/products?sort=NOT_A_SORT", null, 400);
        JsonNode range = http.getJson("/api/v1/catalog/products?priceMin=100&priceMax=10", null, 400);
        assertThat(range.path("error").path("code").asText()).isEqualTo("VALIDATION");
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

    @Test
    void parentCategorySlugIncludesDescendantProducts() throws Exception {
        Cookie admin = http.loginAdmin();
        String tag = Long.toHexString(System.nanoTime());
        JsonNode vat = http.postJson(
                "/api/v1/staff/vat-rates",
                admin,
                """
                        {"name":"VAT %s","percentage":5.5}
                        """.formatted(tag),
                201);
        JsonNode l1 = http.postJson(
                "/api/v1/staff/categories",
                admin,
                """
                        {"parentId":null,"name":"Top %s","description":""}
                        """.formatted(tag),
                201);
        JsonNode l2a = http.postJson(
                "/api/v1/staff/categories",
                admin,
                """
                        {"parentId":"%s","name":"Mid A %s","description":""}
                        """.formatted(l1.get("id").asText(), tag),
                201);
        JsonNode l2b = http.postJson(
                "/api/v1/staff/categories",
                admin,
                """
                        {"parentId":"%s","name":"Mid B %s","description":""}
                        """.formatted(l1.get("id").asText(), tag),
                201);
        JsonNode leafA = http.postJson(
                "/api/v1/staff/categories",
                admin,
                """
                        {"parentId":"%s","name":"Leaf A %s","description":""}
                        """.formatted(l2a.get("id").asText(), tag),
                201);
        JsonNode leafB = http.postJson(
                "/api/v1/staff/categories",
                admin,
                """
                        {"parentId":"%s","name":"Leaf B %s","description":""}
                        """.formatted(l2b.get("id").asText(), tag),
                201);
        SellableProduct inA = publish(admin, vat.get("id").asText(), leafA.get("id").asText(), "Alpha " + tag);
        SellableProduct inB = publish(admin, vat.get("id").asText(), leafB.get("id").asText(), "Bravo " + tag);

        JsonNode top = http.getJson("/api/v1/catalog/products?category=" + l1.get("slug").asText(), null, 200);
        assertThat(top.get("items").toString()).contains(inA.id().toString(), inB.id().toString());
        JsonNode mid = http.getJson("/api/v1/catalog/products?category=" + l2a.get("slug").asText(), null, 200);
        assertThat(mid.get("items").toString()).contains(inA.id().toString());
        assertThat(mid.get("items").toString()).doesNotContain(inB.id().toString());
        JsonNode both = http.getJson(
                "/api/v1/catalog/products?category=" + leafA.get("slug").asText()
                        + "&category=" + leafB.get("slug").asText(),
                null,
                200);
        assertThat(both.get("items").toString()).contains(inA.id().toString(), inB.id().toString());
        assertThat(both.get("totalItems").asInt()).isEqualTo(2);
        assertThat(both.get("items").size()).isLessThanOrEqualTo(27);
        assertThat(both.get("facets").get("brands")).isNotEmpty();
        JsonNode commaJoined = http.getJson(
                "/api/v1/catalog/products?category=" + leafA.get("slug").asText()
                        + "," + leafB.get("slug").asText(),
                null,
                200);
        assertThat(commaJoined.get("totalItems").asInt()).isEqualTo(2);
    }

    private SellableProduct publish(Cookie admin, String vatId, String categoryId, String name) throws Exception {
        String tag = Long.toHexString(System.nanoTime());
        JsonNode product = http.postJson(
                "/api/v1/staff/products",
                admin,
                """
                        {
                          "sku": "SKU-%s",
                          "name": "%s",
                          "brand": "North Field",
                          "priceTtc": 3.49,
                          "vatRateId": "%s",
                          "categoryId": "%s",
                          "descriptionHtml": "<p>A test product description.</p>"
                        }
                        """.formatted(tag, name, vatId, categoryId),
                201);
        UUID productId = UUID.fromString(product.get("id").asText());
        http.postMultipart(
                "/api/v1/staff/products/" + productId + "/images",
                admin,
                new MockMultipartFile("file", "p.png", MediaType.IMAGE_PNG_VALUE, CatalogFixtures.png()),
                201);
        JsonNode withImage = http.getJson("/api/v1/staff/products/" + productId, admin, 200);
        http.postJson(
                "/api/v1/staff/products/" + productId + "/publish",
                admin,
                """
                        {"version":%d}
                        """.formatted(withImage.get("version").asInt()),
                200);
        return new SellableProduct(
                productId,
                "SKU-" + tag,
                name,
                UUID.fromString(vatId),
                UUID.fromString(categoryId),
                "",
                UUID.fromString("00000000-0000-0000-0000-000000000000"),
                0);
    }
}
