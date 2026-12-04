package com.catalog.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import com.catalog.support.AbstractPostgresIT;
import com.catalog.support.ItClient;
import com.fasterxml.jackson.databind.ObjectMapper;

class HealthIT extends AbstractPostgresIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper mapper;

    @Test
    void healthIsPublic() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void openApiRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/swagger-ui/index.html"))
                .andExpect(status().isUnauthorized());
        ItClient http = new ItClient(mockMvc, mapper);
        mockMvc.perform(get("/api/v1/swagger-ui/index.html").cookie(http.loginAdmin()))
                .andExpect(status().isOk());
    }
}
