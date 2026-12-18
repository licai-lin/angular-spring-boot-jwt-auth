package com.springx.authdemo.auth.service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import com.springx.authdemo.auth.dto.TokenResponse;
import com.springx.authdemo.auth.entity.RefreshToken;
import com.springx.authdemo.auth.repository.RefreshTokenRepository;
import com.springx.authdemo.auth.security.JwtProperties;
import com.springx.authdemo.user.entity.User;
import com.springx.authdemo.user.repository.UserRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lets an app stay signed in without asking for the password each time an
 * access token expires.
 * The app uses the access token for API requests and the refresh token to get a
 * new pair.
 *
 * <p>
 * One login creates a "family" of refresh tokens. The first token and all its
 * replacements
 * belong to that family. Signing in on a phone and a laptop creates two
 * separate families.
 */
@Service
public class RefreshTokenService {

    private final SecureRandom random = new SecureRandom();
    private final UserRepository users;
    private final RefreshTokenRepository tokens;
    private final AccessTokenService accessTokens;
    private final JwtProperties settings;
    private final Clock clock;

    public RefreshTokenService(UserRepository users, RefreshTokenRepository tokens,
            AccessTokenService accessTokens, JwtProperties settings, Clock clock) {
        this.users = users;
        this.tokens = tokens;
        this.accessTokens = accessTokens;
        this.settings = settings;
        this.clock = clock;
    }

    /**
     * Starts a session after Spring Security checks the password. A password change
     * or reset
     * increases the password version. Checking it again while holding the account
     * lock prevents
     * a login that used the old password from starting a session after the change.
     */
    @Transactional
    public TokenResponse startSession(Long userId, long authenticatedVersion) {
        // A reset may have committed while the login provider verified the old
        // password.
        User user = users.lockById(userId).filter(User::isEnabled)
                .filter(account -> account.getPasswordVersion() == authenticatedVersion)
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));
        Instant now = clock.instant();
        return issue(user, UUID.randomUUID(), now.plus(settings.sessionLifetime()), now);
    }

    /**
     * Exchanges a refresh token for a new pair. Each refresh token works only once.
     * The transaction keeps both changes together. If saving the replacement fails,
     * the database also undoes the revocation of the old token.
     */
    @Transactional
    public Optional<TokenResponse> rotate(String rawToken) {
        // The access token may have expired, so we use the refresh token to find the
        // account.
        String hash = CredentialDigest.sha256(rawToken);
        Long userId = tokens.findOwner(hash).orElse(null);
        if (userId == null) {
            return Optional.empty();
        }

        // Refresh and logout take the same account lock so one request waits for the
        // other.
        User user = users.lockById(userId).filter(User::isEnabled).orElse(null);
        if (user == null) {
            return Optional.empty();
        }

        // Lock the owner before reading token state, including for competing logout
        // requests.
        RefreshToken token = tokens.lockOwnedToken(userId, hash).orElse(null);
        Instant now = clock.instant();
        if (token == null || !now.isBefore(token.getExpiresAt())) {
            return Optional.empty();
        }

        // Suppose the app exchanged A for B. If A arrives again, it could be a retry or
        // someone using a stolen copy. We cannot tell which, so we also disable B.
        boolean reused = token.isRevoked();
        tokens.revokeFamily(userId, token.getFamilyId(), now);
        if (reused) {
            // The supplied token was already revoked. Commit family revocation before
            // returning 401.
            // Throwing here could undo that change. AuthService raises the error after we
            // return.
            return Optional.empty();
        }

        // Keep the original deadline. Refreshing on day 29 of a 30-day session leaves
        // one day.
        TokenResponse replacement = issue(user, token.getFamilyId(), token.getExpiresAt(), now);
        return Optional.of(replacement);
    }

    /**
     * Stops this login from getting more tokens. Logging out on the phone leaves
     * the laptop
     * signed in. The phone's existing access token can still work until it expires.
     */
    @Transactional
    public void logout(Long userId, String rawToken) {

        users.lockById(userId).filter(User::isEnabled)
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));
        String hash = CredentialDigest.sha256(rawToken);

        // Match the signed-in user's ID too, so a caller cannot log out another user's
        // session.
        Optional<RefreshToken> token = tokens.lockOwnedToken(userId, hash);
        if (token.isPresent()) {
            tokens.revokeFamily(userId, token.get().getFamilyId(), clock.instant());
        }
    }

    /**
     * Creates a token pair for login or refresh. Secure random bytes make the
     * refresh token
     * hard to guess. Base64 turns those bytes into text the app can send back.
     */
    private TokenResponse issue(User user, UUID family, Instant expiresAt, Instant now) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        // We use absolute session expiration. Login sets expiresAt once.
        // Each rotation changes the refresh token but keeps that deadline so
        // repeated refreshes cannot keep the session alive indefinitely.

        // The app gets the original token. We store only its hash so someone who reads
        // the database cannot use the stored value directly to refresh a session.
        tokens.save(new RefreshToken(user.getId(), CredentialDigest.sha256(rawToken), family, expiresAt, now));
        
        return accessTokens.issue(user.getId(), user.getPasswordVersion(), rawToken, now);
    }
}
