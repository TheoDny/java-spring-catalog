package com.catalog.seed;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.catalog.common.error.Errors;
import com.catalog.config.AppProperties;

import jakarta.servlet.http.HttpServletRequest;

@RestController
public class DemoResetController {

    private final AppProperties properties;
    private final ObjectProvider<DemoResetService> reset;

    public DemoResetController(AppProperties properties, ObjectProvider<DemoResetService> reset) {
        this.properties = properties;
        this.reset = reset;
    }

    /**
     * Vercel Cron (GET) weekly reset of the demo dataset. Requires {@code CRON_SECRET}.
     */
    @GetMapping("/api/v1/internal/demo-reset")
    public Map<String, String> reset(HttpServletRequest request) {
        requireCronSecret(request);
        DemoResetService service = reset.getIfAvailable();
        if (service == null || !properties.seed().demo()) {
            throw Errors.notFound();
        }
        service.reset();
        return Map.of("status", "RESET");
    }

    private void requireCronSecret(HttpServletRequest request) {
        String secret = properties.cron() == null ? "" : properties.cron().secret();
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (secret == null || secret.isBlank() || header == null) {
            throw Errors.unauthenticated();
        }
        byte[] expected = ("Bearer " + secret).getBytes(StandardCharsets.UTF_8);
        byte[] actual = header.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, actual)) {
            throw Errors.unauthenticated();
        }
    }
}
