package com.catalog.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.Cookie;

public final class ItClient {

    public static final String CSRF = "X-Catalog-Request";

    private final MockMvc mockMvc;
    private final ObjectMapper mapper;

    public ItClient(MockMvc mockMvc, ObjectMapper mapper) {
        this.mockMvc = mockMvc;
        this.mapper = mapper;
    }

    public Cookie login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .header(CSRF, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        return sessionCookie(result);
    }

    public Cookie loginAdmin() throws Exception {
        return login("admin@example.com", "AdminPassword1!");
    }

    public Cookie register(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .header(CSRF, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s",
                                  "passwordConfirmation": "%s",
                                  "firstName": "Ada",
                                  "lastName": "Lovelace"
                                }
                                """.formatted(email, password, password)))
                .andExpect(status().isCreated())
                .andReturn();
        return sessionCookie(result);
    }

    public JsonNode getJson(String url, Cookie cookie, int expectedStatus) throws Exception {
        MockHttpServletRequestBuilder request = get(url);
        if (cookie != null) {
            request.cookie(cookie);
        }
        return body(mockMvc.perform(request).andExpect(status().is(expectedStatus)).andReturn());
    }

    public JsonNode postJson(String url, Cookie cookie, String json, int expectedStatus) throws Exception {
        MockHttpServletRequestBuilder request = post(url)
                .header(CSRF, "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json);
        if (cookie != null) {
            request.cookie(cookie);
        }
        return body(mockMvc.perform(request).andExpect(status().is(expectedStatus)).andReturn());
    }

    public JsonNode patchJson(String url, Cookie cookie, String json, int expectedStatus) throws Exception {
        MockHttpServletRequestBuilder request = patch(url)
                .header(CSRF, "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json);
        if (cookie != null) {
            request.cookie(cookie);
        }
        return body(mockMvc.perform(request).andExpect(status().is(expectedStatus)).andReturn());
    }

    public JsonNode putJson(String url, Cookie cookie, String json, int expectedStatus) throws Exception {
        MockHttpServletRequestBuilder request = put(url)
                .header(CSRF, "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json);
        if (cookie != null) {
            request.cookie(cookie);
        }
        return body(mockMvc.perform(request).andExpect(status().is(expectedStatus)).andReturn());
    }

    public void putEmpty(String url, Cookie cookie, int expectedStatus) throws Exception {
        MockHttpServletRequestBuilder request = put(url).header(CSRF, "1");
        if (cookie != null) {
            request.cookie(cookie);
        }
        mockMvc.perform(request).andExpect(status().is(expectedStatus));
    }

    public JsonNode postEmpty(String url, Cookie cookie, int expectedStatus) throws Exception {
        MockHttpServletRequestBuilder request = post(url).header(CSRF, "1");
        if (cookie != null) {
            request.cookie(cookie);
        }
        return body(mockMvc.perform(request).andExpect(status().is(expectedStatus)).andReturn());
    }

    public void deleteJson(String url, Cookie cookie, int expectedStatus) throws Exception {
        deleteReturning(url, cookie, expectedStatus);
    }

    public JsonNode deleteReturning(String url, Cookie cookie, int expectedStatus) throws Exception {
        MockHttpServletRequestBuilder request = delete(url).header(CSRF, "1");
        if (cookie != null) {
            request.cookie(cookie);
        }
        return body(mockMvc.perform(request).andExpect(status().is(expectedStatus)).andReturn());
    }

    public JsonNode postMultipart(String url, Cookie cookie, MockMultipartFile file, int expectedStatus) throws Exception {
        var request = multipart(url).file(file).header(CSRF, "1");
        if (cookie != null) {
            request.cookie(cookie);
        }
        return body(mockMvc.perform(request).andExpect(status().is(expectedStatus)).andReturn());
    }

    public JsonNode body(MvcResult result) throws Exception {
        String content = result.getResponse().getContentAsString();
        if (content == null || content.isBlank()) {
            return mapper.createObjectNode();
        }
        return mapper.readTree(content);
    }

    public static Cookie sessionCookie(MvcResult result) {
        return sessionCookie(result.getResponse().getHeader("Set-Cookie"));
    }

    public static Cookie sessionCookie(String setCookie) {
        if (setCookie == null) {
            throw new AssertionError("Missing Set-Cookie");
        }
        String value = setCookie.split(";", 2)[0].trim();
        int eq = value.indexOf('=');
        return new Cookie(eq > 0 ? value.substring(0, eq) : "catalog_session", eq > 0 ? value.substring(eq + 1) : value);
    }

    public static String uniqueEmail(String prefix) {
        return prefix + "-" + Long.toHexString(System.nanoTime()) + "@example.com";
    }
}
