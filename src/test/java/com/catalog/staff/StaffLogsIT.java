package com.catalog.staff;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import com.catalog.mail.EmailKind;
import com.catalog.mail.OutboundEmail;
import com.catalog.mail.OutboundEmailRepository;
import com.catalog.support.AbstractPostgresIT;
import com.catalog.support.ItClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.Cookie;

class StaffLogsIT extends AbstractPostgresIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private OutboundEmailRepository emails;

    private ItClient http;

    @BeforeEach
    void client() {
        http = new ItClient(mockMvc, mapper);
    }

    @Test
    void guestCannotListLogs() throws Exception {
        JsonNode body = http.getJson("/api/v1/staff/logs", null, 401);
        assertThat(body.path("error").path("code").asText()).isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void customerCannotListLogs() throws Exception {
        Cookie customer = http.register(ItClient.uniqueEmail("logs-cust"), "Password1!");
        JsonNode body = http.getJson("/api/v1/staff/logs", customer, 403);
        assertThat(body.path("error").path("code").asText()).isEqualTo("FORBIDDEN");
    }

    @Test
    void employeeCannotListLogs() throws Exception {
        Cookie admin = http.loginAdmin();
        String email = ItClient.uniqueEmail("logs-emp");
        http.postJson(
                "/api/v1/staff/invitations",
                admin,
                """
                        {"email":"%s","role":"EMPLOYEE"}
                        """.formatted(email),
                201);
        http.postJson(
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
        Cookie employee = http.login(email, "Password1!");
        JsonNode body = http.getJson("/api/v1/staff/logs", employee, 403);
        assertThat(body.path("error").path("code").asText()).isEqualTo("FORBIDDEN");
    }

    @Test
    void managerListsLogsAndFiltersAudit() throws Exception {
        Cookie admin = http.loginAdmin();
        String managerEmail = ItClient.uniqueEmail("logs-mgr");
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

        String vatName = "Log VAT " + Long.toHexString(System.nanoTime());
        JsonNode vat = http.postJson(
                "/api/v1/staff/vat-rates",
                admin,
                """
                        {"name":"%s","percentage":5.5}
                        """.formatted(vatName),
                201);

        JsonNode invalid = http.getJson("/api/v1/staff/logs?kind=NOPE", manager, 400);
        assertThat(invalid.path("error").path("code").asText()).isEqualTo("VALIDATION");

        JsonNode page = http.getJson("/api/v1/staff/logs?action=VAT_CREATED&kind=AUDIT&page=1", manager, 200);
        assertThat(page.path("page").asInt()).isEqualTo(1);
        assertThat(page.path("items").isArray()).isTrue();
        assertThat(page.path("items").toString()).contains(vat.get("id").asText());
        assertThat(page.path("items").get(0).path("kind").asText()).isEqualTo("AUDIT");
        assertThat(page.path("items").get(0).path("action").asText()).isEqualTo("VAT_CREATED");
        assertThat(page.path("items").get(0).has("stackTrace")).isFalse();

        JsonNode clamped = http.getJson("/api/v1/staff/logs?action=VAT_CREATED&page=99", manager, 200);
        assertThat(clamped.path("page").asInt()).isEqualTo(clamped.path("pageCount").asInt());
    }

    @Test
    void unhandledFailurePersistsErrorLog() throws Exception {
        Cookie admin = http.loginAdmin();
        http.getJson("/api/v1/__it/boom", admin, 500);
        JsonNode page = http.getJson("/api/v1/staff/logs?kind=ERROR&action=HTTP_UNHANDLED", admin, 200);
        assertThat(page.path("items")).isNotEmpty();
        JsonNode row = page.path("items").get(0);
        assertThat(row.path("kind").asText()).isEqualTo("ERROR");
        assertThat(row.path("httpMethod").asText()).isEqualTo("GET");
        assertThat(row.path("httpPath").asText()).isEqualTo("/api/v1/__it/boom");
        assertThat(row.path("httpStatus").asInt()).isEqualTo(500);
        assertThat(row.path("stackTrace").asText()).contains("forced-it-failure");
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
