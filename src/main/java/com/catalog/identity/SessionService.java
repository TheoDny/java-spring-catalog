package com.catalog.identity;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.config.AppProperties;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Service
public class SessionService {

    private static final Duration ABSOLUTE_TTL = Duration.ofDays(30);

    private final SessionRepository sessions;
    private final TokenHasher hasher;
    private final UserAgentParser userAgentParser;
    private final AppProperties properties;

    public SessionService(
            SessionRepository sessions,
            TokenHasher hasher,
            UserAgentParser userAgentParser,
            AppProperties properties) {
        this.sessions = sessions;
        this.hasher = hasher;
        this.userAgentParser = userAgentParser;
        this.properties = properties;
    }

    @Transactional
    public Session create(Account account, HttpServletRequest request, HttpServletResponse response) {
        String secret = hasher.newSecret();
        UserAgentParser.Parsed parsed = userAgentParser.parse(request.getHeader("User-Agent"));
        Session session = new Session();
        session.setAccount(account);
        session.setSecretHash(hasher.hash(secret));
        session.setDeviceType(truncate(parsed.deviceType()));
        session.setBrowserName(truncate(parsed.browserName()));
        session.setBrowserVersion(truncate(parsed.browserVersion()));
        session.setOperatingSystem(truncate(parsed.operatingSystem()));
        session.setUserAgentLabel(truncate(parsed.label()));
        session.setIpAddress(clientIp(request));
        session.setAcceptLanguage(request.getHeader("Accept-Language"));
        session.setTimeZone(request.getHeader("X-Time-Zone"));
        session.setAbsoluteExpiresAt(Instant.now().plus(ABSOLUTE_TTL));
        sessions.save(session);
        writeCookie(response, secret, false);
        return session;
    }

    public void clearCookie(HttpServletResponse response) {
        writeCookie(response, "", true);
    }

    public Session loadValid(String secret) {
        if (secret == null || secret.isBlank()) {
            return null;
        }
        return sessions.findBySecretHash(hasher.hash(secret))
                .filter(s -> s.getRevokedAt() == null)
                .filter(s -> s.getAbsoluteExpiresAt().isAfter(Instant.now()))
                .orElse(null);
    }

    @Transactional
    public void touch(Session session, HttpServletRequest request) {
        session.setLastSeenAt(Instant.now());
        if (request.getHeader("Accept-Language") != null) {
            session.setAcceptLanguage(request.getHeader("Accept-Language"));
        }
        if (request.getHeader("X-Time-Zone") != null) {
            session.setTimeZone(request.getHeader("X-Time-Zone"));
        }
    }

    @Transactional
    public void revoke(Session session) {
        session.setRevokedAt(Instant.now());
    }

    @Transactional
    public void revokeAll(java.util.UUID accountId) {
        Instant now = Instant.now();
        sessions.findByAccountIdAndRevokedAtIsNullOrderByStartedAtDesc(accountId)
                .forEach(session -> session.setRevokedAt(now));
    }

    @Transactional
    public void revokeAllExcept(java.util.UUID accountId, java.util.UUID keepSessionId) {
        Instant now = Instant.now();
        sessions.findByAccountIdAndRevokedAtIsNullOrderByStartedAtDesc(accountId).stream()
                .filter(session -> !session.getId().equals(keepSessionId))
                .forEach(session -> session.setRevokedAt(now));
    }

    private void writeCookie(HttpServletResponse response, String value, boolean clear) {
        ResponseCookie cookie = ResponseCookie.from(properties.session().cookieName(), value)
                .httpOnly(true)
                .secure(properties.session().cookieSecure())
                .path("/")
                .sameSite(SessionCookies.sameSite(properties.session().cookieSameSite(), properties.session().cookieSecure()))
                .maxAge(clear ? Duration.ZERO : ABSOLUTE_TTL)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String ip = request.getRemoteAddr();
        if ("https://example.net/id/garnet".equals(ip) || "::1".equals(ip)) {
            return "127.0.0.1";
        }
        return ip == null ? "127.0.0.1" : ip;
    }

    private static String truncate(String value) {
        if (value == null) {
            return "Unknown";
        }
        return value.length() > 80 ? value.substring(0, 80) : value;
    }
}
