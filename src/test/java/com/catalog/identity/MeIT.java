package com.catalog.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import com.catalog.support.AbstractPostgresIT;
import com.catalog.support.ItClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.Cookie;

class MeIT extends AbstractPostgresIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper mapper;

    private ItClient http;

    @BeforeEach
    void client() {
        http = new ItClient(mockMvc, mapper);
    }

    @Test
    void unauthenticatedMeIs401() throws Exception {
        mockMvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    void customerCanPatchProfileAndEmail() throws Exception {
        String email = ItClient.uniqueEmail("me");
        Cookie cookie = http.register(email, "Password1!");
        JsonNode me = http.getJson("/api/v1/me", cookie, 200);
        JsonNode patched = http.patchJson(
                "/api/v1/me",
                cookie,
                """
                        {"firstName":"Grace","lastName":"Hopper","version":%d}
                        """.formatted(me.get("version").asInt()),
                200);
        assertThat(patched.get("firstName").asText()).isEqualTo("Grace");
        http.patchJson(
                "/api/v1/me",
                cookie,
                """
                        {"firstName":"Stale","lastName":"Name","version":%d}
                        """.formatted(me.get("version").asInt()),
                409);

        JsonNode current = http.getJson("/api/v1/me", cookie, 200);
        String nextEmail = ItClient.uniqueEmail("me-new");
        JsonNode afterEmail = http.patchJson(
                "/api/v1/me/email",
                cookie,
                """
                        {"email":"%s","currentPassword":"Password1!","version":%d}
                        """.formatted(nextEmail, current.get("version").asInt()),
                200);
        assertThat(afterEmail.get("email").asText()).isEqualTo(nextEmail);
    }

    @Test
    void sessionsListAndRevokeOtherSession() throws Exception {
        String email = ItClient.uniqueEmail("sessions");
        http.register(email, "Password1!");
        Cookie first = http.login(email, "Password1!");
        Cookie second = http.login(email, "Password1!");
        JsonNode sessions = http.getJson("/api/v1/me/sessions", second, 200);
        assertThat(sessions.get("items").size()).isGreaterThanOrEqualTo(2);
        String currentId = null;
        int revoked = 0;
        for (JsonNode item : sessions.get("items")) {
            if (item.get("current").asBoolean()) {
                currentId = item.get("id").asText();
            } else {
                http.deleteJson("/api/v1/me/sessions/" + item.get("id").asText(), second, 204);
                revoked++;
            }
        }
        assertThat(revoked).isGreaterThanOrEqualTo(1);
        mockMvc.perform(get("/api/v1/me").cookie(first)).andExpect(status().isUnauthorized());
        http.deleteJson("/api/v1/me/sessions/" + currentId, second, 409);
    }

    @Test
    void patchPasswordRevokesOtherSessions() throws Exception {
        String email = ItClient.uniqueEmail("pwd");
        http.register(email, "Password1!");
        Cookie first = http.login(email, "Password1!");
        Cookie second = http.login(email, "Password1!");
        http.patchJson(
                "/api/v1/me/password",
                second,
                """
                        {
                          "currentPassword": "Password1!",
                          "password": "Password2!",
                          "passwordConfirmation": "Password2!"
                        }
                        """,
                204);
        mockMvc.perform(get("/api/v1/me").cookie(first)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/me").cookie(second)).andExpect(status().isOk());
    }
}
