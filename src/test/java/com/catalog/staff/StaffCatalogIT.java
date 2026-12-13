package com.catalog.staff;

import static org.assertj.core.api.Assertions.assertThat;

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

class StaffCatalogIT extends AbstractPostgresIT {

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
    void productSkuIsImmutableAndVersioned() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.sharedPublishedProduct(admin, 1);
        JsonNode detail = http.getJson("/api/v1/staff/products/" + product.id(), admin, 200);
        JsonNode skuPatch = http.patchJson(
                "/api/v1/staff/products/" + product.id(),
                admin,
                """
                        {"sku":"CHANGED","version":%d}
                        """.formatted(detail.get("version").asInt()),
                409);
        assertThat(skuPatch.path("error").path("code").asText()).isEqualTo("SKU_IMMUTABLE");

        JsonNode stale = http.patchJson(
                "/api/v1/staff/products/" + product.id(),
                admin,
                """
                        {"name":"Renamed","version":-1}
                        """,
                409);
        assertThat(stale.path("error").path("code").asText()).isEqualTo("VERSION_CONFLICT");

        JsonNode missingVersion = http.patchJson(
                "/api/v1/staff/products/" + product.id(),
                admin,
                """
                        {"name":"No version"}
                        """,
                400);
        assertThat(missingVersion.path("error").path("code").asText()).isEqualTo("VALIDATION");

        JsonNode stringVersion = http.patchJson(
                "/api/v1/staff/products/" + product.id(),
                admin,
                """
                        {"name":"String version","version":"not-an-int"}
                        """,
                400);
        assertThat(stringVersion.path("error").path("code").asText()).isEqualTo("VALIDATION");

        JsonNode listed = http.getJson("/api/v1/staff/products?q=" + product.sku(), admin, 200);
        assertThat(listed.get("items").get(0).get("stockQuantity").asInt()).isEqualTo(1);
    }

    @Test
    void duplicateSkuIsConflict() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 0);
        JsonNode taken = http.postJson(
                "/api/v1/staff/products",
                admin,
                """
                        {
                          "sku": "%s",
                          "name": "Copy",
                          "brand": "North Field",
                          "priceTtc": 3.49,
                          "vatRateId": "%s",
                          "categoryId": "%s",
                          "descriptionHtml": "<p>A test product description.</p>"
                        }
                        """.formatted(product.sku(), product.vatRateId(), product.categoryId()),
                409);
        assertThat(taken.path("error").path("code").asText()).isEqualTo("SKU_TAKEN");
    }

    @Test
    void restockAcceptanceCreatesStockMovement() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.sharedPublishedProduct(admin, 4);
        JsonNode movements = http.getJson(
                "/api/v1/staff/stock/movements?productId=" + product.id(),
                admin,
                200);
        assertThat(movements.get("totalItems").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(movements.get("items").get(0).toString()).contains("RESTOCK");
    }

    @Test
    void reorderProductImagesPutsPermutation() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 0);
        http.postMultipart(
                "/api/v1/staff/products/" + product.id() + "/images",
                admin,
                new MockMultipartFile("file", "q.png", MediaType.IMAGE_PNG_VALUE, CatalogFixtures.png()),
                201);
        JsonNode detail = http.getJson("/api/v1/staff/products/" + product.id(), admin, 200);
        JsonNode images = detail.get("images");
        assertThat(images.size()).isEqualTo(2);
        String first = images.get(0).get("id").asText();
        String second = images.get(1).get("id").asText();
        JsonNode reordered = http.putJson(
                "/api/v1/staff/products/" + product.id() + "/images/order",
                admin,
                """
                        {"imageIds":["%s","%s"]}
                        """.formatted(second, first),
                200);
        assertThat(reordered.get("images").get(0).get("id").asText()).isEqualTo(second);
        assertThat(reordered.get("images").get(0).get("sortOrder").asInt()).isEqualTo(0);
        JsonNode invalid = http.putJson(
                "/api/v1/staff/products/" + product.id() + "/images/order",
                admin,
                """
                        {"imageIds":["%s"]}
                        """.formatted(first),
                400);
        assertThat(invalid.path("error").path("code").asText()).isEqualTo("VALIDATION");
    }

    @Test
    void customerCannotListStaffProducts() throws Exception {
        Cookie customer = http.register(ItClient.uniqueEmail("nostaff"), "Password1!");
        JsonNode body = http.getJson("/api/v1/staff/products", customer, 403);
        assertThat(body.path("error").path("code").asText()).isEqualTo("FORBIDDEN");
    }

    @Test
    void staffProductListClampsPastLastPage() throws Exception {
        Cookie admin = http.loginAdmin();
        fixtures.publishedProduct(admin, 1);
        JsonNode first = http.getJson("/api/v1/staff/products?page=1", admin, 200);
        JsonNode clamped = http.getJson("/api/v1/staff/products?page=999", admin, 200);
        assertThat(clamped.get("page").asInt()).isEqualTo(first.get("pageCount").asInt());
        assertThat(clamped.get("items")).isNotEmpty();
    }

    @Test
    void staffCategoryTreeIncludesLeafProductCount() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 0);
        JsonNode tree = http.getJson("/api/v1/staff/categories", admin, 200);
        JsonNode leaf = findCategory(tree.get("items"), product.categoryId().toString());
        assertThat(leaf).isNotNull();
        assertThat(leaf.get("productCount").asInt()).isEqualTo(1);
    }

    private static JsonNode findCategory(JsonNode nodes, String id) {
        if (nodes == null || !nodes.isArray()) {
            return null;
        }
        for (JsonNode node : nodes) {
            if (id.equals(node.path("id").asText())) {
                return node;
            }
            JsonNode nested = findCategory(node.get("children"), id);
            if (nested != null) {
                return nested;
            }
        }
        return null;
    }

    @Test
    void vatListIncludesCreatedRate() throws Exception {
        Cookie admin = http.loginAdmin();
        String name = "VAT-list-" + Long.toHexString(System.nanoTime());
        http.postJson("/api/v1/staff/vat-rates", admin, "{\"name\":\"%s\",\"percentage\":20}".formatted(name), 201);
        JsonNode list = http.getJson("/api/v1/staff/vat-rates", admin, 200);
        assertThat(list.get("items").toString()).contains(name);
    }
}
