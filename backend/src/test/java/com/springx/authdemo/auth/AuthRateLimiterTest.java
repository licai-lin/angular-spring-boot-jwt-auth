package com.springx.authdemo.auth;

import java.time.Clock;
import java.time.Instant;

import com.springx.authdemo.auth.exception.RateLimitExceededException;
import com.springx.authdemo.auth.service.AuthRateLimiter;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class AuthRateLimiterTest {

    @Test
    void limitsExpireIndependentlyAndSuccessClearsFailures() {
        Clock clock = mock(Clock.class);
        Instant now = Instant.parse("2026-12-16T00:00:00Z");
        when(clock.instant()).thenReturn(now);
        AuthRateLimiter limits = new AuthRateLimiter(clock, 1, 10, 1, 1);
        limits.login("local", "user");
        limits.loginSucceeded("user");
        limits.login("local", "user");
        assertThatThrownBy(() -> limits.login("another", "user")).isInstanceOf(RateLimitExceededException.class);
        limits.refresh("local");
        limits.registration("local");
        assertThatThrownBy(() -> limits.refresh("local")).isInstanceOf(RateLimitExceededException.class);
        when(clock.instant()).thenReturn(now.plusSeconds(60));
        limits.refresh("local");
        assertThatThrownBy(() -> limits.registration("local")).isInstanceOf(RateLimitExceededException.class);
        when(clock.instant()).thenReturn(now.plusSeconds(900));
        limits.registration("local");
        limits.login("local", "user");
    }
}
