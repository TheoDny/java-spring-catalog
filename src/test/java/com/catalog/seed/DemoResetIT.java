package com.catalog.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.catalog.catalog.ProductRepository;
import com.catalog.identity.Account;
import com.catalog.identity.AccountRepository;
import com.catalog.identity.AccountRole;
import com.catalog.support.AbstractPostgresIT;
import com.catalog.support.CatalogFixtures;

class DemoResetIT extends AbstractPostgresIT {

    private static final String CRON_SECRET = "test-cron-secret-16";

    @DynamicPropertySource
    static void enableSeedAndCron(DynamicPropertyRegistry registry) {
        registry.add("app.seed.demo", () -> "true");
        registry.add("app.seed.password", () -> "DemoPassword1!");
        registry.add("app.cron.secret", () -> CRON_SECRET);
    }

    @Autowired
    private MockMvc mockMvc;

    @AfterAll
    static void dropCachedFixtures() {
        CatalogFixtures.clearShared();
    }

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private ProductRepository products;

    @Test
    void rejectsMissingOrWrongCronSecret() throws Exception {
        mockMvc.perform(get("/api/v1/internal/demo-reset"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
        mockMvc.perform(get("/api/v1/internal/demo-reset").header(HttpHeaders.AUTHORIZATION, "Bearer wrong"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void wipesExtraRowsAndReseedsDemoCatalog() throws Exception {
        Account extra = new Account();
        extra.setEmail("extra@localhost.com");
        extra.setPasswordHash("not-a-real-hash");
        extra.setFirstName("Extra");
        extra.setLastName("User");
        extra.setRole(AccountRole.CUSTOMER);
        accounts.saveAndFlush(extra);
        assertThat(accounts.findByEmailIgnoreCase("extra@localhost.com")).isPresent();

        mockMvc.perform(get("/api/v1/internal/demo-reset").header(HttpHeaders.AUTHORIZATION, "Bearer " + CRON_SECRET))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESET"));

        assertThat(accounts.findByEmailIgnoreCase("extra@localhost.com")).isEmpty();
        assertThat(accounts.findByEmailIgnoreCase("customer@localhost.com")).isPresent();
        assertThat(accounts.findByEmailIgnoreCase("admin@example.com")).isPresent();
        assertThat(products.findBySkuIgnoreCase("DEMO-001")).isPresent();
        assertThat(products.count()).isGreaterThanOrEqualTo(27);
    }
}
