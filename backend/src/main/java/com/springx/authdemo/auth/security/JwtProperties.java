package com.springx.authdemo.auth.security;

import java.time.Duration;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Holds the settings AuthLab uses to issue and check access tokens (JWTs).
 * At startup, {@code @ConfigurationProperties} tells Spring Boot to read the
 * {@code authlab.jwt} settings. For example, {@code access-lifetime: 15m}
 * becomes a 15-minute {@link Duration} that services read with {@code accessLifetime()}.
 *
 * <p>At login and refresh, AuthLab puts the issuer (who issued the token) and
 * audience (which API the token is for) into each access token. On protected requests,
 * Spring Security checks both against these same settings. For example, a token meant
 * only for another API fails the audience check even if its signature is valid.
 *
 * <p>After construction, {@code @Validated} tells Spring to apply the {@code @NotBlank}
 * rules. A missing, empty or spaces-only issuer or audience stops startup so we catch
 * the configuration error before anyone tries to sign in.
 */
@Validated
@ConfigurationProperties("authlab.jwt")
public record JwtProperties(@NotBlank String issuer, @NotBlank String audience,
                            Duration accessLifetime, Duration sessionLifetime) {

    // Java runs these lifetime checks even when a test creates JwtProperties directly.
    public JwtProperties {
        // The login response reports expiresIn in whole seconds. A lifetime of 500ms
        // would tell the client it has zero seconds left to use the token.
        if (accessLifetime == null || accessLifetime.toSeconds() < 1) {
            throw new IllegalArgumentException("access-lifetime must be at least 1s");
        }
        // If both lifetimes were 15 minutes, the session would end just as the first
        // access token expired. With a 30-day session, the client can use a valid
        // refresh token to get a new access token without asking the user to sign in again.
        // Refreshing keeps the original session end date.
        if (sessionLifetime == null || sessionLifetime.compareTo(accessLifetime) <= 0) {
            throw new IllegalArgumentException("session-lifetime must exceed access-lifetime");
        }
    }
}
