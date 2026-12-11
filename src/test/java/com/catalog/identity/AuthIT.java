package com.catalog.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.catalog.mail.EmailKind;
import com.catalog.mail.OutboundEmail;
import com.catalog.mail.OutboundEmailRepository;
import com.catalog.support.AbstractPostgresIT;
import com.catalog.support.ItClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.Cookie;

class AuthIT extends AbstractPostgresIT {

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
    void duplicateEmailIsConflictForCustomerAndAdmin() throws Exception {
        String email = ItClient.uniqueEmail("dup");
        http.register(email, "Password1!");
        http.postJson(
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
                409);
        JsonNode adminTaken = http.postJson(
                "/api/v1/auth/register",
                null,
                """
                        {
                          "email": "admin@example.com",
                          "password": "Password1!",
                          "passwordConfirmation": "Password1!",
                          "firstName": "Ada",
                          "lastName": "Lovelace"
                        }
                        """,
                409);
        assertThat(adminTaken.path("error").path("code").asText()).isEqualTo("EMAIL_TAKEN");
    }

    @Test
    void passwordMismatchIsValidation() throws Exception {
        JsonNode body = http.postJson(
                "/api/v1/auth/register",
                null,
                """
                        {
                          "email": "%s",
                          "password": "Password1!",
                          "passwordConfirmation": "Password2!",
                          "firstName": "Ada",
                          "lastName": "Lovelace"
                        }
                        """.formatted(ItClient.uniqueEmail("mismatch")),
                400);
        assertThat(body.path("error").path("code").asText()).isEqualTo("VALIDATION");
        assertThat(emails.findAll()).noneMatch(e -> e.getKind() == EmailKind.PASSWORD_RESET && e.getToEmail().contains("mismatch"));
    }

    @Test
    void loginRejectsUnknownAndWrongPasswordTheSameWay() throws Exception {
        String email = ItClient.uniqueEmail("login");
        http.register(email, "Password1!");
        mockMvc.perform(post("/api/v1/auth/login")
                        .header(ItClient.CSRF, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"WrongPass1!"}
                                """.formatted(email)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"));
        mockMvc.perform(post("/api/v1/auth/login")
                        .header(ItClient.CSRF, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"missing-%s","password":"Password1!"}
                                """.formatted(email)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void customerAndAdminShareLoginEndpoint() throws Exception {
        String email = ItClient.uniqueEmail("shared");
        Cookie customer = http.register(email, "Password1!");
        mockMvc.perform(get("/api/v1/me").cookie(customer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CUSTOMER"));
        Cookie admin = http.loginAdmin();
        mockMvc.perform(get("/api/v1/me").cookie(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void logoutRevokesOnlyCurrentSession() throws Exception {
        String email = ItClient.uniqueEmail("logout");
        http.register(email, "Password1!");
        Cookie first = http.login(email, "Password1!");
        Cookie second = http.login(email, "Password1!");
        mockMvc.perform(post("/api/v1/auth/logout").header(ItClient.CSRF, "1").cookie(first))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/me").cookie(first)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/me").cookie(second))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void passwordResetHidesUnknownEmailAndConfirmsKnownToken() throws Exception {
        String unknown = ItClient.uniqueEmail("unknown-reset");
        http.postJson("/api/v1/auth/password-resets", null, "{\"email\":\"%s\"}".formatted(unknown), 204);
        assertThat(emails.findAll()).noneMatch(e -> unknown.equalsIgnoreCase(e.getToEmail()));

        String email = ItClient.uniqueEmail("reset");
        Cookie oldSession = http.register(email, "Password1!");
        http.postJson("/api/v1/auth/password-resets", null, "{\"email\":\"%s\"}".formatted(email), 204);
        String token = resetToken(email);
        http.postJson(
                "/api/v1/auth/password-resets/confirm",
                null,
                """
                        {"token":"%s","password":"Password2!","passwordConfirmation":"Password2!"}
                        """.formatted(token),
                204);
        http.postJson(
                "/api/v1/auth/password-resets/confirm",
                null,
                """
                        {"token":"%s","password":"Password3!","passwordConfirmation":"Password3!"}
                        """.formatted(token),
                404);
        mockMvc.perform(get("/api/v1/me").cookie(oldSession)).andExpect(status().isUnauthorized());
        Cookie session = http.login(email, "Password2!");
        mockMvc.perform(get("/api/v1/me").cookie(session)).andExpect(status().isOk());
    }

    @Test
    void invitationPreviewAndAccept() throws Exception {
        Cookie admin = http.loginAdmin();
        String email = ItClient.uniqueEmail("invite");
        http.postJson(
                "/api/v1/staff/invitations",
                admin,
                """
                        {"email":"%s","role":"EMPLOYEE"}
                        """.formatted(email),
                201);
        http.getJson("/api/v1/auth/invitations/not-a-token", null, 404);
        String token = invitationToken(email);
        JsonNode preview = http.getJson("/api/v1/auth/invitations/" + token, null, 200);
        assertThat(preview.get("email").asText()).isEqualTo(email);
        assertThat(preview.get("role").asText()).isEqualTo("EMPLOYEE");
        JsonNode accepted = http.postJson(
                "/api/v1/auth/invitations/" + token + "/accept",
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
        http.getJson("/api/v1/auth/invitations/" + token, null, 404);
    }

    private String resetToken(String email) {
        OutboundEmail mail = emails.findAll().stream()
                .filter(e -> email.equalsIgnoreCase(e.getToEmail()))
                .filter(e -> e.getKind() == EmailKind.PASSWORD_RESET)
                .reduce((a, b) -> b)
                .orElseThrow();
        int idx = mail.getBody().indexOf("token=");
        assertThat(idx).isGreaterThanOrEqualTo(0);
        return mail.getBody().substring(idx + "token=".length()).trim().split("\\s+")[0];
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
