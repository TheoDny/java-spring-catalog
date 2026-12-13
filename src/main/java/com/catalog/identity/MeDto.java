package com.catalog.identity;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class MeDto {

    private MeDto() {
    }

    public record MeResponse(
            UUID id,
            String email,
            String firstName,
            String lastName,
            AccountRole role,
            String photoUrl,
            Instant createdAt,
            int version) {
    }

    public record PatchMeRequest(String firstName, String lastName, int version) {
    }

    public record PatchEmailRequest(String email, String currentPassword, int version) {
    }

    public record PatchPasswordRequest(String currentPassword, String password, String passwordConfirmation) {
    }

    public record PhotoResponse(String photoUrl) {
    }

    public record SessionItem(
            UUID id,
            String deviceType,
            String browserName,
            String browserVersion,
            String operatingSystem,
            String userAgentLabel,
            String ipAddress,
            Instant startedAt,
            Instant lastSeenAt,
            boolean current,
            String acceptLanguage,
            String timeZone) {
    }

    public record SessionsResponse(List<SessionItem> items) {
    }
}
