package com.catalog.identity;

import org.springframework.stereotype.Component;

import nl.basjes.parse.useragent.UserAgent;
import nl.basjes.parse.useragent.UserAgentAnalyzer;

@Component
public class UserAgentParser {

    private final UserAgentAnalyzer analyzer = UserAgentAnalyzer.newBuilder()
            .hideMatcherLoadStats()
            .withCache(10000)
            .build();

    public Parsed parse(String raw) {
        String ua = raw == null || raw.isBlank() ? "Unknown" : raw;
        UserAgent agent = analyzer.parse(ua);
        return new Parsed(
                value(agent, "DeviceClass", "Unknown"),
                value(agent, "AgentName", "Unknown"),
                value(agent, "AgentVersion", "Unknown"),
                value(agent, "OperatingSystemName", "Unknown"),
                value(agent, "AgentNameVersionMajor", "Unknown"));
    }

    private static String value(UserAgent agent, String field, String fallback) {
        String value = agent.getValue(field);
        return value == null || value.isBlank() || "??".equals(value) ? fallback : value;
    }

    public record Parsed(
            String deviceType,
            String browserName,
            String browserVersion,
            String operatingSystem,
            String label
    ) {
    }
}
