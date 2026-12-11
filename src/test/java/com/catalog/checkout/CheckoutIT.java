package com.catalog.checkout;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import com.catalog.mail.EmailKind;
import com.catalog.mail.OutboundEmail;
import com.catalog.mail.OutboundEmailRepository;
import com.catalog.support.AbstractPostgresIT;
import com.catalog.support.CatalogFixtures;
import com.catalog.support.CatalogFixtures.SellableProduct;
import com.catalog.support.ItClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.Cookie;

class CheckoutIT extends AbstractPostgresIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private OutboundEmailRepository emails;

    private ItClient http;
    private CatalogFixtures fixtures;

    @BeforeEach
    void client() {
        http = new ItClient(mockMvc, mapper);
        fixtures = new CatalogFixtures(http);
    }

    @Test
    void guestPreviewAndPreorderThenPay() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 4);
        String email = ItClient.uniqueEmail("guest-order");
        String body = CatalogFixtures.guestAddressJson(email, product.id(), 1);

        JsonNode preview = http.postJson("/api/v1/checkout/preview", null, body, 200);
        assertThat(preview.get("canConfirm").asBoolean()).isTrue();
        assertThat(preview.get("totalTtc").decimalValue()).isEqualByComparingTo("3.49");

        JsonNode preorder = http.postJson("/api/v1/checkout/preorders", null, body, 201);
        assertThat(preorder.get("status").asText()).isEqualTo("PREORDER");
        String unpaid = preorder.get("unpaidToken").asText();
        assertThat(unpaid).isNotBlank();
        OutboundEmail preorderMail = latestMail(email, EmailKind.ORDER_PREORDER);
        assertThat(preorderMail.getSaleOrderReference()).isEqualTo(preorder.get("reference").asText());
        assertThat(preorderMail.getBody()).contains("/preorders/" + unpaid);

        JsonNode unpaidView = http.getJson("/api/v1/preorders/unpaid/" + unpaid, null, 200);
        assertThat(unpaidView.get("status").asText()).isEqualTo("PREORDER");

        JsonNode paid = http.postEmpty("/api/v1/preorders/unpaid/" + unpaid + "/pay", null, 200);
        assertThat(paid.get("status").asText()).isEqualTo("PLACED");
        String accessToken = paid.get("accessToken").asText();
        assertThat(accessToken).isNotBlank();
        OutboundEmail placedMail = latestMail(email, EmailKind.ORDER_PLACED);
        assertThat(placedMail.getBody()).contains("/orders/" + accessToken);
        assertThat(placedMail.getBody()).doesNotContain("/orders/access/");
    }

    @Test
    void guestEmailOfCustomerRequiresLogin() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 2);
        String email = ItClient.uniqueEmail("already-customer");
        http.register(email, "Password1!");
        JsonNode conflict = http.postJson(
                "/api/v1/checkout/preorders",
                null,
                CatalogFixtures.guestAddressJson(email, product.id(), 1),
                409);
        assertThat(conflict.path("error").path("code").asText()).isEqualTo("EMAIL_IS_CUSTOMER");
    }

    @Test
    void registerTransfersUnpaidGuestPreorder() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 2);
        String email = ItClient.uniqueEmail("transfer");
        JsonNode preorder = http.postJson(
                "/api/v1/checkout/preorders",
                null,
                CatalogFixtures.guestAddressJson(email, product.id(), 1),
                201);
        JsonNode registered = http.postJson(
                "/api/v1/auth/register",
                null,
                """
                        {
                          "email": "%s",
                          "password": "Password1!",
                          "passwordConfirmation": "Password1!",
                          "firstName": "Ada",
                          "lastName": "Lovelace"
                        }
                        """.formatted(email),
                201);
        assertThat(registered.get("transferredPreorderId").asText()).isEqualTo(preorder.get("id").asText());
    }

    @Test
    void customerPreorderPayAndStaffFulfillment() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 3);
        String shopperEmail = ItClient.uniqueEmail("shopper");
        Cookie customer = http.register(shopperEmail, "Password1!");
        JsonNode address = http.postJson(
                "/api/v1/account/addresses",
                customer,
                """
                        {
                          "fullName": "Ada Lovelace",
                          "line1": "1 rue test",
                          "line2": null,
                          "city": "Paris",
                          "postalCode": "75001",
                          "country": "FR",
                          "defaultAddress": true
                        }
                        """,
                201);
        http.postJson(
                "/api/v1/cart/lines",
                customer,
                """
                        {"productId":"%s","quantity":1}
                        """.formatted(product.id()),
                200);
        JsonNode preorder = http.postJson(
                "/api/v1/checkout/preorders",
                customer,
                """
                        {
                          "lines": [{"productId":"%s","quantity":1}],
                          "addressId": "%s"
                        }
                        """.formatted(product.id(), address.get("id").asText()),
                201);
        String orderId = preorder.get("id").asText();
        OutboundEmail preorderMail = latestMail(shopperEmail, EmailKind.ORDER_PREORDER);
        assertThat(preorderMail.getBody()).contains("/account/orders/" + orderId);
        JsonNode paid = http.postEmpty("/api/v1/account/orders/" + orderId + "/pay", customer, 200);
        assertThat(paid.get("status").asText()).isEqualTo("PLACED");
        assertThat(paid.get("delivery").get("timeline").get(0).get("status").asText()).isEqualTo("PENDING");

        JsonNode preparing = http.postEmpty("/api/v1/staff/orders/" + orderId + "/start-preparation", admin, 200);
        assertThat(preparing.get("status").asText()).isEqualTo("PREPARING");
        JsonNode shipped = http.postEmpty("/api/v1/staff/orders/" + orderId + "/dispatch", admin, 200);
        assertThat(shipped.get("status").asText()).isEqualTo("SHIPPED");
        JsonNode customerDenied = http.postEmpty(
                "/api/v1/staff/orders/" + orderId + "/mark-delivered", customer, 403);
        assertThat(customerDenied.path("error").path("code").asText()).isEqualTo("FORBIDDEN");
        JsonNode delivered = http.postEmpty("/api/v1/staff/orders/" + orderId + "/mark-delivered", admin, 200);
        assertThat(delivered.get("status").asText()).isEqualTo("DELIVERED");
        assertThat(delivered.get("delivery").get("timeline").findValuesAsText("status"))
                .containsExactly("PENDING", "PREPARING", "IN_TRANSIT", "DELIVERED");

        JsonNode past = http.getJson("/api/v1/account/orders?list=PAST", customer, 200);
        assertThat(past.get("items").toString()).contains(orderId);
    }

    @Test
    void customerUnpaidPreorderLimitIsThree() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 4);
        Cookie customer = http.register(ItClient.uniqueEmail("limit"), "Password1!");
        JsonNode address = http.postJson(
                "/api/v1/account/addresses",
                customer,
                """
                        {
                          "fullName": "Ada Lovelace",
                          "line1": "1 rue test",
                          "line2": null,
                          "city": "Paris",
                          "postalCode": "75001",
                          "country": "FR",
                          "defaultAddress": true
                        }
                        """,
                201);
        String body = """
                {
                  "lines": [{"productId":"%s","quantity":1}],
                  "addressId": "%s"
                }
                """.formatted(product.id(), address.get("id").asText());
        http.postJson("/api/v1/checkout/preorders", customer, body, 201);
        http.postJson("/api/v1/checkout/preorders", customer, body, 201);
        http.postJson("/api/v1/checkout/preorders", customer, body, 201);
        JsonNode denied = http.postJson("/api/v1/checkout/preorders", customer, body, 409);
        assertThat(denied.path("error").path("code").asText()).isEqualTo("PREORDER_LIMIT");
        assertThat(denied.path("error").path("details").path("limit").asInt()).isEqualTo(3);
        assertThat(denied.path("error").path("details").path("count").asInt()).isEqualTo(3);
        assertThat(denied.path("error").path("details").path("expiresAt").asText()).isNotBlank();
        assertThat(denied.path("error").path("details").path("preorders")).hasSize(3);
        assertThat(denied.path("error").path("details").path("preorders").get(0).path("expiresAt").asText()).isNotBlank();
    }

    @Test
    void customerCanCancelPreorder() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 2);
        Cookie customer = http.register(ItClient.uniqueEmail("cancel"), "Password1!");
        JsonNode address = http.postJson(
                "/api/v1/account/addresses",
                customer,
                """
                        {
                          "fullName": "Ada Lovelace",
                          "line1": "1 rue test",
                          "line2": null,
                          "city": "Paris",
                          "postalCode": "75001",
                          "country": "FR",
                          "defaultAddress": true
                        }
                        """,
                201);
        JsonNode preorder = http.postJson(
                "/api/v1/checkout/preorders",
                customer,
                """
                        {
                          "lines": [{"productId":"%s","quantity":1}],
                          "addressId": "%s"
                        }
                        """.formatted(product.id(), address.get("id").asText()),
                201);
        JsonNode cancelled = http.postEmpty("/api/v1/account/orders/" + preorder.get("id").asText() + "/cancel", customer, 200);
        assertThat(cancelled.get("deleted").asBoolean()).isTrue();
    }

    @Test
    void guestPreorderIsRateLimitedPerEmail() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 1);
        String email = ItClient.uniqueEmail("guest-rl");
        String body = CatalogFixtures.guestAddressJson(email, product.id(), 1);
        for (int i = 0; i < 5; i++) {
            http.postJson("/api/v1/checkout/preorders", null, body, 201);
        }
        JsonNode denied = http.postJson("/api/v1/checkout/preorders", null, body, 429);
        assertThat(denied.path("error").path("code").asText()).isEqualTo("RATE_LIMITED");
    }

    @Test
    void guestCancelCapsRestoredLinesAtRemainingStock() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 3);
        String firstEmail = ItClient.uniqueEmail("guest-cap-a");
        String secondEmail = ItClient.uniqueEmail("guest-cap-b");
        JsonNode first = http.postJson(
                "/api/v1/checkout/preorders",
                null,
                CatalogFixtures.guestAddressJson(firstEmail, product.id(), 2),
                201);
        http.postJson(
                "/api/v1/checkout/preorders",
                null,
                CatalogFixtures.guestAddressJson(secondEmail, product.id(), 1),
                201);
        JsonNode cancelled = http.postEmpty(
                "/api/v1/preorders/unpaid/" + first.get("unpaidToken").asText() + "/cancel",
                null,
                200);
        assertThat(cancelled.get("deleted").asBoolean()).isTrue();
        assertThat(cancelled.get("restoredLines").get(0).get("quantity").asInt()).isEqualTo(2);
        JsonNode productAfter = http.getJson("/api/v1/staff/products/" + product.id(), admin, 200);
        assertThat(cancelled.get("restoredLines").get(0).get("quantity").asInt())
                .isLessThanOrEqualTo(productAfter.get("stockQuantity").asInt());
    }

    @Test
    void guestReplaceReleasesOldReservationBeforeStockCheck() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 5);
        String email = ItClient.uniqueEmail("guest-replace");
        String body = CatalogFixtures.guestAddressJson(email, product.id(), 5);
        JsonNode first = http.postJson("/api/v1/checkout/preorders", null, body, 201);
        assertThat(first.get("status").asText()).isEqualTo("PREORDER");
        JsonNode second = http.postJson("/api/v1/checkout/preorders", null, body, 201);
        assertThat(second.get("id").asText()).isNotEqualTo(first.get("id").asText());
        assertThat(second.get("status").asText()).isEqualTo("PREORDER");
        http.getJson("/api/v1/preorders/unpaid/" + first.get("unpaidToken").asText(), null, 404);
    }

    @Test
    void checkoutMergesDuplicateProductLinesBeforeStockCheck() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 6);
        String email = ItClient.uniqueEmail("dup-lines");
        JsonNode preview = http.postJson(
                "/api/v1/checkout/preview",
                null,
                """
                        {
                          "email": "%s",
                          "lines": [
                            {"productId": "%s", "quantity": 3},
                            {"productId": "%s", "quantity": 3}
                          ],
                          "address": {
                            "fullName": "Ada Lovelace",
                            "line1": "1 rue test",
                            "line2": null,
                            "city": "Paris",
                            "postalCode": "75001",
                            "country": "FR"
                          }
                        }
                        """.formatted(email, product.id(), product.id()),
                200);
        assertThat(preview.get("lines")).hasSize(1);
        assertThat(preview.get("lines").get(0).get("quantity").asInt()).isEqualTo(6);
        assertThat(preview.get("adjustments")).isEmpty();
    }

    @Test
    void guestRejectsMalformedEmail() throws Exception {
        JsonNode error = http.postJson(
                "/api/v1/checkout/preorders",
                null,
                CatalogFixtures.guestAddressJson("ada@", java.util.UUID.randomUUID(), 1),
                400);
        assertThat(error.path("error").path("code").asText()).isEqualTo("VALIDATION");
    }

    @Test
    void staffPreviewBlocksConfirm() throws Exception {
        Cookie admin = http.loginAdmin();
        JsonNode preview = http.postJson(
                "/api/v1/checkout/preview",
                admin,
                """
                        {"lines":[],"email":"x@example.com"}
                        """,
                200);
        assertThat(preview.get("canConfirm").asBoolean()).isFalse();
        assertThat(preview.get("blockReason").asText()).isEqualTo("STAFF_CANNOT_ORDER");
    }

    private OutboundEmail latestMail(String to, EmailKind kind) {
        return emails.findAll().stream()
                .filter(e -> to.equalsIgnoreCase(e.getToEmail()))
                .filter(e -> e.getKind() == kind)
                .reduce((a, b) -> b)
                .orElseThrow();
    }
}
