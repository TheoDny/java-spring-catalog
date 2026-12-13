package com.catalog.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import jakarta.servlet.http.Cookie;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.catalog.support.AbstractPostgresIT;

class AuthFlowIT extends AbstractPostgresIT {

    private static final String CSRF = "X-Catalog-Request";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void registerLoginAndLogout() throws Exception {
        MockHttpServletResponse register = mockMvc.perform(post("/api/v1/auth/register")
                        .header(CSRF, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "customer@example.com",
                                  "password": "Password1!",
                                  "passwordConfirmation": "Password1!",
                                  "firstName": "Ada",
                                  "lastName": "Lovelace"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Set-Cookie"))
                .andReturn()
                .getResponse();

        String cookie = firstCookieValue(register.getHeader("Set-Cookie"));

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .header(CSRF, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"customer@example.com","password":"Password1!"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        Cookie sessionCookie = sessionCookie(loginResult.getResponse().getHeader("Set-Cookie"));

        mockMvc.perform(get("/api/v1/me").cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("customer@example.com"));

        mockMvc.perform(post("/api/v1/auth/logout").header(CSRF, "1").cookie(sessionCookie))
                .andExpect(status().isNoContent());
    }

    private static Cookie sessionCookie(String setCookie) {
        String value = firstCookieValue(setCookie);
        int eq = value.indexOf('=');
        return new Cookie(eq > 0 ? value.substring(0, eq) : "catalog_session", eq > 0 ? value.substring(eq + 1) : value);
    }

    private static String firstCookieValue(String setCookie) {
        if (setCookie == null) {
            return "";
        }
        return setCookie.split(";", 2)[0].trim();
    }

    @Test
    void adminCreatesVatRate() throws Exception {
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .header(CSRF, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin@example.com","password":"AdminPassword1!"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        Cookie session = sessionCookie(login.getResponse().getHeader("Set-Cookie"));

        mockMvc.perform(post("/api/v1/staff/vat-rates")
                        .header(CSRF, "1")
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Test 10%","percentage":10.0}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Test 10%"));
    }

    @Test
    void staffCannotCreatePreorder() throws Exception {
        Cookie session = sessionCookie(mockMvc.perform(post("/api/v1/auth/login")
                        .header(CSRF, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@example.com\",\"password\":\"AdminPassword1!\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getHeader("Set-Cookie"));

        mockMvc.perform(post("/api/v1/checkout/preorders")
                        .header(CSRF, "1")
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "guest@example.com",
                                  "lines": [],
                                  "address": {
                                    "fullName": "Ada",
                                    "line1": "1 rue test",
                                    "line2": null,
                                    "city": "Paris",
                                    "postalCode": "75001",
                                    "country": "FR"
                                  }
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("STAFF_CANNOT_ORDER"));
    }

    @Test
    void registerRequiresCsrf() throws Exception {
        var result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"x@example.com","password":"Password1!","passwordConfirmation":"Password1!","firstName":"A","lastName":"B"}
                                """))
                .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(400);
    }
}
