package com.springx.authdemo.auth;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;

import com.springx.authdemo.support.ApiTest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RefreshTokenIntegrationTest extends ApiTest {

    @Test
    void rotatesOnceAndReuseRevokesOnlyThatSession() throws Exception {
        var session = newSession();
        Long id = userId();
        UUID family = jdbc.queryForObject("select family_id from refresh_tokens where user_id = ?", UUID.class, id);
        Instant expiry = expiry(family);
        var otherDevice = login(email);
        var next = pair(refresh(session.refreshToken()));
        assertThat(next.refreshToken()).isNotEqualTo(session.refreshToken());
        assertThat(next.accessToken()).isNotEqualTo(session.accessToken());
        assertThat(expiry(family)).isEqualTo(expiry);
        refresh(session.refreshToken()).andExpect(status().isUnauthorized());
        refresh(next.refreshToken()).andExpect(status().isUnauthorized());
        refresh(otherDevice.refreshToken()).andExpect(status().isOk());
    }

    private Instant expiry(UUID family) {
        return jdbc.queryForObject("select expires_at from refresh_tokens where family_id = ? and revoked_at is null",
                java.sql.Timestamp.class, family).toInstant();
    }

    @Test
    void rejectsExpiredUnknownAndMalformedTokens() throws Exception {
        var session = newSession();
        jdbc.update("""
                update refresh_tokens set created_at = now() - interval '31 days',
                expires_at = now() - interval '1 day' where user_id = ?
                """, userId());
        refresh(session.refreshToken()).andExpect(status().isUnauthorized());
        refresh("a".repeat(43)).andExpect(status().isUnauthorized());
        refresh("bad").andExpect(status().isBadRequest());
    }

    @Test
    void concurrentUseCommitsFamilyRevocation() throws Exception {
        String token = newSession().refreshToken();
        CyclicBarrier start = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                start.await();
                return refresh(token).andReturn().getResponse().getStatus();
            });
            start.await();
            int second = refresh(token).andReturn().getResponse().getStatus();
            assertThat(new int[]{first.get(), second}).containsExactlyInAnyOrder(200, 401);
        }
        assertThat(jdbc.queryForObject("select count(*) from refresh_tokens where user_id = ?",
                Long.class, userId())).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from refresh_tokens where user_id = ? and revoked_at is null",
                Long.class, userId())).isZero();
    }
}
