package com.catalog.account;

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

class AccountIT extends AbstractPostgresIT {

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
    void staffCannotOpenCustomerOverview() throws Exception {
        Cookie admin = http.loginAdmin();
        mockMvc.perform(get("/api/v1/account/overview").cookie(admin))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    void customerManagesAddresses() throws Exception {
        Cookie customer = http.register(ItClient.uniqueEmail("addr"), "Password1!");
        JsonNode overview = http.getJson("/api/v1/account/overview", customer, 200);
        assertThat(overview.get("firstName").asText()).isEqualTo("Ada");
        assertThat(overview.get("defaultAddress").isNull()).isTrue();

        JsonNode first = http.postJson(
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
        assertThat(first.get("default").asBoolean()).isTrue();

        JsonNode second = http.postJson(
                "/api/v1/account/addresses",
                customer,
                """
                        {
                          "fullName": "Ada Work",
                          "line1": "2 rue bureau",
                          "line2": null,
                          "city": "Lyon",
                          "postalCode": "69001",
                          "country": "FR",
                          "defaultAddress": false
                        }
                        """,
                201);
        http.postEmpty("/api/v1/account/addresses/" + second.get("id").asText() + "/default", customer, 200);
        JsonNode listed = http.getJson("/api/v1/account/addresses", customer, 200);
        assertThat(listed.get("items").size()).isEqualTo(2);

        http.deleteJson("/api/v1/account/addresses/" + first.get("id").asText(), customer, 204);
        JsonNode leftover = http.getJson("/api/v1/account/addresses", customer, 200);
        assertThat(leftover.get("items").size()).isEqualTo(1);
        http.deleteJson("/api/v1/account/addresses/" + leftover.get("items").get(0).get("id").asText(), customer, 409);
    }
}
