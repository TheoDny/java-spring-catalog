package com.catalog.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String publicBaseUrl,
        Cors cors,
        Session session,
        Email email,
        Admin admin,
        S3 s3,
        Seed seed,
        Cron cron
) {
    public record Cors(String allowedOrigins) {
    }

    public record Session(String cookieName, boolean cookieSecure, String cookieSameSite) {
    }

    public record Email(boolean enabled, String from) {
    }

    public record Admin(String email, String password) {
    }

    public record Seed(boolean demo, String password) {
    }

    public record Cron(String secret) {
    }

    public record S3(
            String endpoint,
            String region,
            boolean pathStyle,
            String accessKey,
            String secretAccessKey,
            String bucketPublic,
            String bucketPrivate,
            String publicBaseUrl
    ) {
    }
}
