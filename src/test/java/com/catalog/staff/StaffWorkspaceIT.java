package com.catalog.staff;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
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

class StaffWorkspaceIT extends AbstractPostgresIT {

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
    void employeeCannotInviteOrManageVat() throws Exception {
        Cookie admin = http.loginAdmin();
        String email = ItClient.uniqueEmail("emp");
        http.postJson(
                "/api/v1/staff/invitations",
                admin,
                """
                        {"email":"%s","role":"EMPLOYEE"}
                        """.formatted(email),
                201);
        JsonNode accepted = http.postJson(
                "/api/v1/auth/invitations/" + invitationToken(email) + "/accept",
                null,
                """
                        {
                          "password": "Password1!",
                          "passwordConfirmation": "Password1!",
                          "firstName": "Alex",
                          "lastName": "Employee"
                        }
                        """,
                201);
        assertThat(accepted.path("me").path("role").asText()).isEqualTo("EMPLOYEE");
        Cookie employee = http.login(email, "Password1!");
        http.postJson(
                "/api/v1/staff/invitations",
                employee,
                """
                        {"email":"%s","role":"EMPLOYEE"}
                        """.formatted(ItClient.uniqueEmail("blocked")),
                403);
        http.postJson("/api/v1/staff/vat-rates", employee, "{\"name\":\"Nope\",\"percentage\":5.5}", 403);
        http.getJson("/api/v1/staff/accounts", employee, 403);
    }

    @Test
    void adminListsStaffAccountsWithoutQuery() throws Exception {
        Cookie admin = http.loginAdmin();
        JsonNode body = http.getJson("/api/v1/staff/accounts", admin, 200);
        assertThat(body.path("items").isArray()).isTrue();
        assertThat(body.path("items")).isNotEmpty();
    }

    @Test
    void managerCannotInviteAdmin() throws Exception {
        Cookie admin = http.loginAdmin();
        String managerEmail = ItClient.uniqueEmail("mgr-invite");
        http.postJson(
                "/api/v1/staff/invitations",
                admin,
                """
                        {"email":"%s","role":"MANAGER"}
                        """.formatted(managerEmail),
                201);
        http.postJson(
                "/api/v1/auth/invitations/" + invitationToken(managerEmail) + "/accept",
                null,
                """
                        {
                          "password": "Password1!",
                          "passwordConfirmation": "Password1!",
                          "firstName": "Morgan",
                          "lastName": "Manager"
                        }
                        """,
                201);
        Cookie manager = http.login(managerEmail, "Password1!");
        JsonNode denied = http.postJson(
                "/api/v1/staff/invitations",
                manager,
                """
                        {"email":"%s","role":"ADMIN"}
                        """.formatted(ItClient.uniqueEmail("admin-invite")),
                403);
        assertThat(denied.path("error").path("code").asText()).isEqualTo("FORBIDDEN");
    }

    @Test
    void pendingInvitationCannotBeDuplicated() throws Exception {
        Cookie admin = http.loginAdmin();
        String email = ItClient.uniqueEmail("pending");
        http.postJson(
                "/api/v1/staff/invitations",
                admin,
                """
                        {"email":"%s","role":"EMPLOYEE"}
                        """.formatted(email),
                201);
        JsonNode again = http.postJson(
                "/api/v1/staff/invitations",
                admin,
                """
                        {"email":"%s","role":"EMPLOYEE"}
                        """.formatted(email),
                409);
        assertThat(again.path("error").path("code").asText()).isEqualTo("PENDING_INVITATION");
    }

    @Test
    void homepageSelectionsUsePublishedProducts() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 2);
        JsonNode homepage = http.getJson("/api/v1/staff/homepage", admin, 200);
        http.patchJson(
                "/api/v1/staff/homepage",
                admin,
                """
                        {"version":%d,"selectionsDescription":"Picks"}
                        """.formatted(homepage.get("version").asInt()),
                200);
        JsonNode afterPatch = http.getJson("/api/v1/staff/homepage", admin, 200);
        http.putJson(
                "/api/v1/staff/homepage/selections",
                admin,
                """
                        {"version":%d,"productIds":["%s"]}
                        """.formatted(afterPatch.get("version").asInt(), product.id()),
                200);
        JsonNode home = http.getJson("/api/v1/home", null, 200);
        assertThat(home.get("selections").get("description").asText()).isEqualTo("Picks");
        assertThat(home.get("selections").get("products").toString()).contains(product.id().toString());
    }

    @Test
    void homepageHeroAndSlideCopyAppearOnHome() throws Exception {
        Cookie admin = http.loginAdmin();
        JsonNode homepage = http.getJson("/api/v1/staff/homepage", admin, 200);
        http.patchJson(
                "/api/v1/staff/homepage",
                admin,
                """
                        {"version":%d,"selectionsDescription":"%s","hero":{"kicker":"KICKER","title":"Hero title","ctaLabel":"Shop now","ctaHref":"/catalog"}}
                        """.formatted(homepage.get("version").asInt(), homepage.path("selectionsDescription").asText("")),
                200);
        JsonNode afterHero = http.getJson("/api/v1/staff/homepage", admin, 200);
        JsonNode carousel = afterHero.get("carousel");
        if (carousel == null || carousel.isEmpty()) {
            JsonNode created = http.postMultipart(
                    "/api/v1/staff/homepage/carousel?href=/catalog&kicker=LISTEN&title=Audio%20picks&ctaLabel=Shop%20audio",
                    admin,
                    new MockMultipartFile("file", "slide.png", MediaType.IMAGE_PNG_VALUE, CatalogFixtures.png()),
                    201);
            assertThat(created.get("kicker").asText()).isEqualTo("LISTEN");
            assertThat(created.get("title").asText()).isEqualTo("Audio picks");
        } else {
            http.patchJson(
                    "/api/v1/staff/homepage/carousel/" + carousel.get(0).get("id").asText(),
                    admin,
                    """
                            {"href":"/catalog","kicker":"LISTEN","title":"Audio picks","ctaLabel":"Shop audio"}
                            """,
                    200);
        }
        JsonNode home = http.getJson("/api/v1/home", null, 200);
        assertThat(home.get("hero").get("title").asText()).isEqualTo("Hero title");
        assertThat(home.get("hero").get("ctaHref").asText()).isEqualTo("/catalog");
        assertThat(home.get("carousel").get(0).get("title").asText()).isEqualTo("Audio picks");
        assertThat(home.get("carousel").get(0).get("kicker").asText()).isEqualTo("LISTEN");
    }

    @Test
    void staffOrdersListIncludesPlacedGuestOrder() throws Exception {
        Cookie admin = http.loginAdmin();
        SellableProduct product = fixtures.publishedProduct(admin, 2);
        String email = ItClient.uniqueEmail("staff-orders");
        JsonNode preorder = http.postJson(
                "/api/v1/checkout/preorders",
                null,
                CatalogFixtures.guestAddressJson(email, product.id(), 1),
                201);
        http.postEmpty("/api/v1/preorders/unpaid/" + preorder.get("unpaidToken").asText() + "/pay", null, 200);
        JsonNode list = http.getJson("/api/v1/staff/orders?status=PLACED", admin, 200);
        assertThat(list.get("items").toString()).contains(preorder.get("id").asText());
        JsonNode detail = http.getJson("/api/v1/staff/orders/" + preorder.get("id").asText(), admin, 200);
        assertThat(detail.get("status").asText()).isEqualTo("PLACED");
    }

    @Test
    void carouselRejectsNonImage() throws Exception {
        Cookie admin = http.loginAdmin();
        MockMultipartFile file = new MockMultipartFile("file", "notes.txt", MediaType.TEXT_PLAIN_VALUE, "hello".getBytes());
        JsonNode body = http.postMultipart("/api/v1/staff/homepage/carousel?href=/catalog", admin, file, 400);
        assertThat(body.path("error").path("code").asText()).isEqualTo("VALIDATION");
    }

    private String invitationToken(String email) {
        OutboundEmail mail = emails.findAll().stream()
                .filter(e -> email.equalsIgnoreCase(e.getToEmail()))
                .filter(e -> e.getKind() == EmailKind.INVITATION)
                .reduce((a, b) -> b)
                .orElseThrow();
        String marker = "/auth/invitation/";
        int idx = mail.getBody().indexOf(marker);
        assertThat(idx).isGreaterThanOrEqualTo(0);
        return mail.getBody().substring(idx + marker.length()).trim().split("\\s+")[0];
    }
}
