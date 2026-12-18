package com.springx.authdemo.auth.service;

import java.time.Clock;
import java.util.Locale;

import com.springx.authdemo.auth.PasswordPolicy;
import com.springx.authdemo.auth.dto.*;
import com.springx.authdemo.auth.security.AuthLabUserDetailsService.LoginUser;
import com.springx.authdemo.auth.exception.DuplicateEmailException;
import com.springx.authdemo.auth.exception.InvalidRefreshTokenException;
import com.springx.authdemo.common.exception.InvalidFieldException;
import com.springx.authdemo.user.dto.UserProfileResponse;
import com.springx.authdemo.user.entity.User;
import com.springx.authdemo.user.repository.UserRepository;
import com.springx.authdemo.user.service.UserService;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Coordinates account creation and sign-in. Spring Security checks the password,
 * and RefreshTokenService manages each login session from sign-in to logout.
 */
@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AuthenticationManager authentication;
    private final RefreshTokenService sessions;
    private final AuthRateLimiter limiter;
    private final Clock clock;

    public AuthService(UserRepository users, PasswordEncoder encoder, AuthenticationManager authentication,
                       RefreshTokenService sessions, AuthRateLimiter limiter, Clock clock) {
        this.users = users;
        this.encoder = encoder;
        this.authentication = authentication;
        this.sessions = sessions;
        this.limiter = limiter;
        this.clock = clock;
    }

    /**
     * Creates an account and returns the public profile fields. The app still needs
     * to call login before it can make requests that require an access token.
     */
    public UserProfileResponse register(RegisterRequest request, String address) {
        // Limit repeated sign-ups from one IP before spending time on database calls and hashing.
        limiter.registration(address);

        String email = normalizeEmail(request.email());
        PasswordPolicy.validateNew(request.password(), "password");
        UserService.validateProfile(request.displayName(), request.timezone());
        
        if (users.findByLoginEmail(email).isPresent()) {
            throw new DuplicateEmailException();
        }

        // Store a one-way hash so a database leak does not directly expose the password.
        // Spring Security can later check a login attempt against this hash.
        String hash = encoder.encode(request.password());
        User user = new User(email, hash, request.displayName(), request.timezone(), clock.instant());
        
        try {
            // One repository transaction keeps password hashing outside the write transaction.
            return UserProfileResponse.from(users.saveAndFlush(user));
        
        } catch (DataIntegrityViolationException exception) {
            // Two sign-ups can both find the same email available before either saves.
            // The database allows only one to succeed. Report a duplicate only for the
            // email constraint so unrelated database errors still reach the error handler.
            if (exception.getCause() instanceof ConstraintViolationException violation
                    && "uq_users_email".equals(violation.getConstraintName())) {
                throw new DuplicateEmailException();
            }
            throw exception;
        }
    }

    /**
     * Checks the supplied password against the saved hash through Spring Security.
     * An existing password can still work even if the rules for new passwords have changed.
     */
    public TokenResponse login(LoginRequest request, String address) {
        
        // Normalize the email before applying account-based rate limits.
        String email = normalizeEmail(request.email());

        // Alice@example.com and alice@example.com share one limit, so changing
        // capitalization cannot give someone extra password guesses.
        limiter.login(address, email);
        var credentials = UsernamePasswordAuthenticationToken.unauthenticated(email, request.password());
        
        // Authenticate before clearing login failures or issuing tokens.
        Authentication result = authentication.authenticate(credentials);
        limiter.loginSucceeded(email);
        LoginUser user = (LoginUser) result.getPrincipal();
        
        // LoginUser uses the account ID as its name. The session service checks the
        // password version again in case a reset happened while login was in progress.
        // This stops the old password from starting a session after the reset.
        return sessions.startSession(Long.valueOf(result.getName()), user.getPasswordVersion());
    }

    /**
     * Lets the app get a new token pair when its access token expires, without asking
     * for the password again. The app must save the replacement refresh token.
     * Reusing the old one can signal theft, so the service blocks further refreshes
     * for that login, even if the reuse was an accidental retry.
     */
    public TokenResponse refresh(RefreshTokenRequest request, String address) {
        limiter.refresh(address);
        return sessions.rotate(request.refreshToken()).orElseThrow(InvalidRefreshTokenException::new);
    }

    /**
     * Stops the selected session from getting new tokens. For example, signing out
     * on a phone leaves a separate laptop login active. The phone's existing access
     * token can still work until it expires.
     */
    public void logout(Long userId, LogoutRequest request) {
        sessions.logout(userId, request.refreshToken());
    }

    /**
     * Applies the same lowercase rules on every server, regardless of its language settings.
     * Some letters become longer when lowercased, so check the database limit afterward.
     */
    static String normalizeEmail(String email) {
        String normalized = email.toLowerCase(Locale.ROOT);
        if (normalized.length() > 255) {
            throw new InvalidFieldException("email", "Must be at most 255 characters.");
        }
        return normalized;
    }
}
