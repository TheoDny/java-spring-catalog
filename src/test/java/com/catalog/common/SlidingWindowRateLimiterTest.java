package com.catalog.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.catalog.common.error.ApiException;
import com.catalog.common.error.ErrorCode;

class SlidingWindowRateLimiterTest {

    @Test
    void rejectsWhenMaxAttemptsExceeded() {
        SlidingWindowRateLimiter limiter = new SlidingWindowRateLimiter();
        limiter.check("k", 2, Duration.ofMinutes(15));
        limiter.check("k", 2, Duration.ofMinutes(15));
        assertThatThrownBy(() -> limiter.check("k", 2, Duration.ofMinutes(15)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getCode()).isEqualTo(ErrorCode.RATE_LIMITED);
                    assertThat(api.getDetails()).containsKey("retryAfterSeconds");
                });
        limiter.check("other", 2, Duration.ofMinutes(15));
    }
}
