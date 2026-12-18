package com.springx.authdemo.auth.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.springx.authdemo.auth.dto.TokenResponse;
import com.springx.authdemo.auth.security.JwtProperties;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

/**
 * Creates a short-lived access token (JWT) when a user logs in or refreshes a session.
 * The app can then request the user's profile without sending the password again.
 * For example, it calls GET /api/v1/users/me with the header
 * {@code Authorization: Bearer <accessToken>}.
 */
@Service
public class AccessTokenService {

    private final JwtEncoder encoder;
    private final JwtProperties settings;

    public AccessTokenService(JwtEncoder encoder, JwtProperties settings) {
        this.encoder = encoder;
        this.settings = settings;
    }

    public TokenResponse issue(Long userId, long passwordVersion, String refreshToken, Instant now) {
       
        // Claims are facts stored in the token. The API checks who issued it (issuer)
        // and which API it is for (audience) so it can reject tokens meant for another API.
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(settings.issuer())
                .audience(List.of(settings.audience()))
                
                // The subject tells /users/me whose profile to load after the token passes validation.
                .subject(userId.toString())
                
                // A password change or reset raises the account's version. If it goes from 2 to 3,
                // the API rejects tokens marked 2 on the next request, even before they expire.
                .claim("pwd_ver", passwordVersion)
                
                // A unique ID distinguishes two tokens issued to the same user in the same second.
                .id(UUID.randomUUID().toString())
                
                // Expiry limits how long someone can use a stolen access token.
                // With a 15-minute lifetime, a token issued at 10:00 expires at 10:15.
                .issuedAt(now)
                .expiresAt(now.plus(settings.accessLifetime()))
                .build();
                
        // Signing lets the API detect edits, such as someone changing the user ID from 42 to 43.
        // Anyone holding the JWT can read its claims, so keep passwords and refresh tokens out.
        Jwt jwt = encoder.encode(JwtEncoderParameters.from(claims));
        
        // RefreshTokenService supplies the separate refresh token the app can use to get a new pair.
        // The lifetime in seconds tells the app when the access token expires (15 minutes = 900 seconds).
        return new TokenResponse(jwt.getTokenValue(), refreshToken, "Bearer", settings.accessLifetime().toSeconds());
    }
}
