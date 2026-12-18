package com.springx.authdemo.auth.service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import com.springx.authdemo.auth.PasswordPolicy;
import com.springx.authdemo.auth.dto.ChangePasswordRequest;
import com.springx.authdemo.auth.dto.ResetPasswordRequest;
import com.springx.authdemo.auth.repository.RefreshTokenRepository;
import com.springx.authdemo.common.exception.InvalidFieldException;
import com.springx.authdemo.user.entity.User;
import com.springx.authdemo.user.repository.UserRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lets users choose a new password by proving they know the current one
 * or by using a one-time link sent to their email address.
 * Both paths end existing sessions so every device must sign in again.
 */
@Service
public class PasswordService {

    static final Duration LINK_LIFETIME = Duration.ofMinutes(15);

    private final SecureRandom random = new SecureRandom();
    private final UserRepository users;
    private final RefreshTokenRepository tokens;
    private final PasswordEncoder encoder;
    private final AuthRateLimiter limiter;
    private final Clock clock;

    public PasswordService(UserRepository users, RefreshTokenRepository tokens, PasswordEncoder encoder,
            AuthRateLimiter limiter, Clock clock) {
        this.users = users;
        this.tokens = tokens;
        this.encoder = encoder;
        this.limiter = limiter;
        this.clock = clock;
    }

    /**
     * Checks the current password even when the user is signed in.
     * This stops someone at an unattended laptop from taking over the account
     * just because the owner left the app open.
     */
    @Transactional
    public void change(Long id, ChangePasswordRequest request) {
        limiter.changePassword(id);

        // An older password may still be correct even if today's rules would reject it.
        PasswordPolicy.validateNew(request.newPassword(), "newPassword");

        User user = users.lockById(id).filter(User::isEnabled)
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));

        if (!encoder.matches(request.currentPassword(), user.getPasswordHash())) {

            // A bad current password is a form error. A 401 would trigger JWT rotation.
            throw new InvalidFieldException("currentPassword", "Current password is incorrect.");
        }

        replace(user, request.newPassword());
    }

    /**
     * Prepares a link for the email worker after a "Forgot password" request.
     * If the account is missing or disabled, the worker skips the email.
     * The public response stays the same so callers cannot tell who has an account.
     */
    @Transactional
    public Optional<ResetLink> issueReset(String email) {

        User user = users.lockByEmail(email).filter(User::isEnabled).orElse(null);
        if (user == null) {
            return Optional.empty();
        }

        // Random bytes make the token hard to guess. Base64 makes it safe to put in a
        // URL.
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        // Store only a hash so someone reading the database cannot use it as a reset
        // link.
        // A link issued at 10:05 replaces one issued at 10:00, even before its 15
        // minutes are up.
        user.requestReset(CredentialDigest.sha256(token), clock.instant().plus(LINK_LIFETIME));

        return Optional.of(new ResetLink(user.getEmail(), token));
    }

    record ResetLink(String recipient, String token) {

        // Java normally prints every record field. Keep the email and token out of
        // accidental logs.
        @Override
        public String toString() {
            return "ResetLink[redacted]";
        }
    }

    /**
     * Checks the link when the user submits a new password. Opening the email
     * link alone leaves it available while the user fills in the form.
     */
    @Transactional
    public void reset(ResetPasswordRequest request, String address) {

        // Anyone can reach this form without signing in, so limit attempts by IP
        // address.
        limiter.resetPassword(address);

        PasswordPolicy.validateNew(request.newPassword(), "newPassword");
        String hash = CredentialDigest.sha256(request.token());

        // If two tabs submit the same link together, the second waits for the first.
        // A successful reset clears the saved hash before the lock is released.
        User user = users.lockByResetHash(hash)
                .filter(account -> account.acceptsReset(hash, clock.instant()))
                .orElseThrow(() -> new InvalidFieldException("token", "Invalid or expired reset link."));

        replace(user, request.newPassword());
    }

    /**
     * Saves the password hash and ends old sessions in the same database
     * transaction.
     * If revoking sessions fails, the password update rolls back too.
     */
    private void replace(User user, String password) {
        String hash = encoder.encode(password);
        Instant now = clock.instant();

        // Clearing the reset link prevents reuse. Raising the password version
        // invalidates old access tokens.
        user.replacePassword(hash, now);

        // A lost phone could otherwise use its refresh token to get a new access token.
        tokens.revokeAll(user.getId(), now);

        // Clear failed login attempts so earlier guesses do not block the user's next
        // sign-in.
        limiter.loginSucceeded(user.getEmail());
    }
}
