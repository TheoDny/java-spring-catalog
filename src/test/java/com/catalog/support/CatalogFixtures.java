package com.catalog.support;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.servlet.http.Cookie;

public final class CatalogFixtures {

    private static final java.util.Map<Integer, SellableProduct> SHARED = new java.util.concurrent.ConcurrentHashMap<>();

    private final ItClient http;

    public CatalogFixtures(ItClient http) {
        this.http = http;
    }

    public record SellableProduct(
            UUID id,
            String sku,
            String name,
            UUID vatRateId,
            UUID categoryId,
            String categorySlug,
            UUID supplierId,
            int stockQuantity) {
    }

    public static void clearShared() {
        SHARED.clear();
    }

    public SellableProduct sharedPublishedProduct(Cookie admin, int stockQuantity) throws Exception {
        SellableProduct cached = SHARED.get(stockQuantity);
        if (cached != null) {
            return cached;
        }
        SellableProduct created = publishedProduct(admin, stockQuantity);
        SHARED.put(stockQuantity, created);
        return created;
    }

    public SellableProduct publishedProduct(Cookie admin, int stockQuantity) throws Exception {
        String tag = Long.toHexString(System.nanoTime());
        JsonNode vat = http.postJson(
                "/api/v1/staff/vat-rates",
                admin,
                """
                        {"name":"VAT %s","percentage":5.5}
                        """.formatted(tag),
                201);
        UUID vatId = UUID.fromString(vat.get("id").asText());

        JsonNode l1 = http.postJson(
                "/api/v1/staff/categories",
                admin,
                """
                        {"parentId":null,"name":"L1 %s","description":""}
                        """.formatted(tag),
                201);
        JsonNode l2 = http.postJson(
                "/api/v1/staff/categories",
                admin,
                """
                        {"parentId":"%s","name":"L2 %s","description":""}
                        """.formatted(l1.get("id").asText(), tag),
                201);
        JsonNode l3 = http.postJson(
                "/api/v1/staff/categories",
                admin,
                """
                        {"parentId":"%s","name":"L3 %s","description":""}
                        """.formatted(l2.get("id").asText(), tag),
                201);
        UUID categoryId = UUID.fromString(l3.get("id").asText());
        String slug = l3.get("slug").asText();

        JsonNode supplier = http.postJson(
                "/api/v1/staff/suppliers",
                admin,
                """
                        {"name":"Supplier %s","description":"Test supplier"}
                        """.formatted(tag),
                201);
        UUID supplierId = UUID.fromString(supplier.get("id").asText());

        String sku = "SKU-" + tag;
        String name = "Product " + tag;
        JsonNode product = http.postJson(
                "/api/v1/staff/products",
                admin,
                """
                        {
                          "sku": "%s",
                          "name": "%s",
                          "brand": "North Field",
                          "priceTtc": 3.49,
                          "vatRateId": "%s",
                          "categoryId": "%s",
                          "descriptionHtml": "<p>A test product description.</p>"
                        }
                        """.formatted(sku, name, vatId, categoryId),
                201);
        UUID productId = UUID.fromString(product.get("id").asText());

        http.postMultipart(
                "/api/v1/staff/products/" + productId + "/images",
                admin,
                new MockMultipartFile("file", "p.png", MediaType.IMAGE_PNG_VALUE, png()),
                201);

        JsonNode withImage = http.getJson("/api/v1/staff/products/" + productId, admin, 200);
        http.postJson(
                "/api/v1/staff/products/" + productId + "/publish",
                admin,
                """
                        {"version":%d}
                        """.formatted(withImage.get("version").asInt()),
                200);

        http.putEmpty("/api/v1/staff/products/" + productId + "/suppliers/" + supplierId, admin, 204);

        if (stockQuantity > 0) {
            restock(admin, supplierId, productId, stockQuantity);
        }
        return new SellableProduct(productId, sku, name, vatId, categoryId, slug, supplierId, stockQuantity);
    }

    public void restock(Cookie admin, UUID supplierId, UUID productId, int quantity) throws Exception {
        JsonNode draft = http.postJson(
                "/api/v1/staff/restocks",
                admin,
                """
                        {"supplierId":"%s"}
                        """.formatted(supplierId),
                201);
        String restockId = draft.get("id").asText();
        http.patchJson(
                "/api/v1/staff/restocks/" + restockId,
                admin,
                """
                        {"version":%d,"lines":[{"productId":"%s","orderedQuantity":%d,"comment":null}]}
                        """.formatted(draft.get("version").asInt(), productId, quantity),
                200);
        http.postEmpty("/api/v1/staff/restocks/" + restockId + "/send", admin, 200);
        JsonNode sent = http.getJson("/api/v1/staff/restocks/" + restockId, admin, 200);
        http.postJson(
                "/api/v1/staff/restocks/" + restockId + "/decision",
                admin,
                """
                        {"version":%d,"accepted":[{"productId":"%s","acceptedQuantity":%d}]}
                        """.formatted(sent.get("version").asInt(), productId, quantity),
                200);
    }

    public static byte[] png() {
        try {
            BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public static String guestAddressJson(String email, UUID productId, int quantity) {
        return """
                {
                  "email": "%s",
                  "lines": [{"productId": "%s", "quantity": %d}],
                  "address": {
                    "fullName": "Ada Lovelace",
                    "line1": "1 rue test",
                    "line2": null,
                    "city": "Paris",
                    "postalCode": "75001",
                    "country": "FR"
                  }
                }
                """.formatted(email, productId, quantity);
    }
}
