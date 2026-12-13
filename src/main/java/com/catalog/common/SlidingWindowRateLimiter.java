package com.catalog.common;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.Errors;

@Component
public class SlidingWindowRateLimiter {

    private final ConcurrentHashMap<String, Deque<Instant>> hits = new ConcurrentHashMap<>();

    public void check(String key, int maxAttempts, Duration window) {
        Instant now = Instant.now();
        Instant cutoff = now.minus(window);
        Deque<Instant> queue = hits.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (queue) {
            while (!queue.isEmpty() && queue.peekFirst().isBefore(cutoff)) {
                queue.removeFirst();
            }
            if (queue.size() >= maxAttempts) {
                Instant retryAt = queue.peekFirst().plus(window);
                long retryAfterSeconds = Math.max(1, Duration.between(now, retryAt).getSeconds());
                throw Errors.of(
                        HttpStatus.TOO_MANY_REQUESTS,
                        ErrorCode.RATE_LIMITED,
                        "Too many requests.",
                        Map.of("retryAfterSeconds", retryAfterSeconds));
            }
            queue.addLast(now);
        }
    }
}
