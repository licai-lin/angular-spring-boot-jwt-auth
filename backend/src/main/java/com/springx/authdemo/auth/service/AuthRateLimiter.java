package com.springx.authdemo.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import com.springx.authdemo.auth.exception.RateLimitExceededException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Limits how often someone can try an action, such as signing in or requesting
 * a reset email.
 * This slows down password guessing and helps protect users from unwanted
 * emails.
 *
 * <p>
 * Spring shares this component across requests in one running application.
 * Each server keeps its own counters in memory and loses them when it restarts.
 */
@Component
public class AuthRateLimiter {

    // A flood of different email addresses could otherwise make the map grow
    // without a limit.
    private static final int MAX_KEYS = 20_000;

    // Each key identifies one counter. For example, login:192.0.2.1 and
    // refresh:192.0.2.1
    // keep separate counts even though both requests came from the same IP address.
    private final Map<String, Window> windows = new HashMap<>();

    private final Clock clock;
    private final int registrationLimit;
    private final int loginLimit;
    private final int failureLimit;
    private final int refreshLimit;
    private Instant nextCleanupCheckAt = Instant.MIN;

    // Spring reads the limits from configuration. The number after each colon is
    // the default.
    // Tests can supply a Clock that moves forward 15 minutes without making anyone
    // wait.
    public AuthRateLimiter(Clock clock,
            @Value("${authlab.limits.registrations:5}") int registrationLimit,
            @Value("${authlab.limits.logins:20}") int loginLimit,
            @Value("${authlab.limits.failures:5}") int failureLimit,
            @Value("${authlab.limits.refreshes:30}") int refreshLimit) {
        this.clock = clock;
        this.registrationLimit = registrationLimit;
        this.loginLimit = loginLimit;
        this.failureLimit = failureLimit;
        this.refreshLimit = refreshLimit;
    }

    // Limit sign-ups from one IP even if each request uses a different email
    // address.
    public void registration(String address) {
        consume("register:" + address, registrationLimit, 15);
    }

    /**
     * The IP limit slows down someone trying many accounts from one location.
     * The email limit slows down guesses against one account from many locations.
     */
    public void login(String address, String email) {
        consume("login:" + address, loginLimit, 1);

        // Count in-flight attempts so parallel requests cannot bypass the failure
        // limit.
        consume(accountKey(email), failureLimit, 15);
    }

    // A successful login or password replacement clears earlier guesses for this
    // email.
    // The IP counter still counts all login attempts, including successful ones.
    public synchronized void loginSucceeded(String email) {
        windows.remove(accountKey(email));
    }

    // The user is signed in, so we can limit attempts by account even if they
    // switch networks.
    public void changePassword(Long id) {
        consume("change:" + id, 5, 15);
    }

    // Limit both the sender's IP and the recipient. Even from different IPs, a
    // fourth
    // request for the same email within its 15-minute window is blocked.
    public void forgotPassword(String address, String email) {
        consume("forgot:" + address, 10, 15);
        consume("recipient:" + CredentialDigest.sha256(email), 3, 15);
    }

    // Anyone can submit a reset token without signing in, so limit attempts by IP.
    public void resetPassword(String address) {
        consume("reset:" + address, 10, 15);
    }

    // A client stuck in a retry loop can otherwise keep asking for new tokens.
    public void refresh(String address) {
        consume("refresh:" + address, refreshLimit, 1);
    }

    // The same email gives the same key without putting the email itself in the
    // map.
    private String accountKey(String email) {
        return "account:" + CredentialDigest.sha256(email);
    }

    /**
     * Counts one attempt or throws an exception that the API turns into HTTP 429.
     * The Retry-After header tells the client how many seconds to wait.
     *
     * <p>
     * With one attempt left, two requests could both read the same count and both
     * pass.
     * The synchronized keyword makes them take turns checking and updating the
     * counter.
     */
    private synchronized void consume(String key, int limit, int minutes) {
        Instant now = clock.instant();

        // Scan for expired counters at most once a minute to avoid scanning on every
        // request.
        if (!now.isBefore(nextCleanupCheckAt)) {

            // Each counter has its own end time. Remove it only when that time has been
            // reached or passed.
            windows.values().removeIf(window -> !now.isBefore(window.end()));
            nextCleanupCheckAt = now.plusSeconds(60);
        }

        Window window = windows.get(key);

        // At capacity, reject new keys so existing counters still protect their
        // accounts.
        if (window == null && windows.size() >= MAX_KEYS) {
            throw new RateLimitExceededException(60);
        }

        // The first attempt starts a fixed window. For example, a 15-minute window
        // starting at 10:02 ends at 10:17 even if another attempt arrives at 10:16.
        if (window == null || !now.isBefore(window.end())) {
            window = new Window(0, now.plus(Duration.ofMinutes(minutes)));
        }

        if (window.count() >= limit) {
            long seconds = Duration.between(now, window.end()).toSeconds();
            // A fraction of a second rounds down to zero. Ask the client to wait at least
            // one second.
            throw new RateLimitExceededException(Math.max(1, seconds));
        }

        windows.put(key, new Window(window.count() + 1, window.end()));
    }

    // A window stores how many attempts have been counted and when the count
    // expires.
    private record Window(int count, Instant end) {
    }
}
