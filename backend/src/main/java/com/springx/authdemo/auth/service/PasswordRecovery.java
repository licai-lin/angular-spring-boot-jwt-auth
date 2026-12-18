package com.springx.authdemo.auth.service;

import java.net.URI;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Handles "Forgot password" requests. A background worker checks the account
 * and sends a reset link so the caller does not have to wait for the mail server.
 * The password changes only when the user submits a valid token and a new password.
 */
@Service
public class PasswordRecovery {

    private static final Logger LOG = LoggerFactory.getLogger(PasswordRecovery.class);

    private final AuthRateLimiter limiter;
    private final PasswordService passwords;
    private final TaskExecutor executor;
    private final JavaMailSender mail;
    private final String from;
    private final String origin;

    // Spring uses @Qualifier to select the recovery worker pool and @Value to read
    // the sender address and the website where users choose a new password.
    public PasswordRecovery(AuthRateLimiter limiter, PasswordService passwords,
            @Qualifier("recoveryExecutor") TaskExecutor executor, JavaMailSender mail,
            @Value("${authlab.recovery.from}") String from,
            @Value("${authlab.recovery.origin}") URI origin, Environment environment) {

        // Build links from the configured website so a caller cannot redirect the token
        // to another site. Only the local development app may use HTTP outside production.
        boolean local = !environment.acceptsProfiles(Profiles.of("prod"))
                && "http://localhost:4207".equals(origin.toString());
                
        if (!local && (!"https".equals(origin.getScheme()) || origin.getHost() == null
                || origin.getUserInfo() != null || !origin.getPath().isEmpty()
                || origin.getQuery() != null || origin.getFragment() != null)) {
            throw new IllegalArgumentException("Expected a trusted HTTPS frontend origin without a path");
        }
        this.limiter = limiter;
        this.passwords = passwords;
        this.executor = executor;
        this.mail = mail;
        this.from = from;
        this.origin = origin.toString();
    }

    /**
     * Limits requests by IP address and by recipient to help prevent email flooding.
     * For example, Alice@example.com and alice@example.com share the same limit.
     */
    public void request(String suppliedEmail, String address) {

        String email = AuthService.normalizeEmail(suppliedEmail);
        
        limiter.forgotPassword(address, email);
        // A demo without a sender still returns the same generic response for every email.
        if (from.isBlank()) {
            return;
        }
        // Queue even unknown addresses so response timing does not depend on account
        // existence.

        try {
            executor.execute(() -> deliver(email));
        } catch (TaskRejectedException exception) {
            // This request was dropped. The usual response does not guarantee delivery.
            LOG.warn("Password recovery queue is full");
        }
    }

    /**
     * Sends a link only for an enabled account. If the account is missing or disabled,
     * issueReset returns an empty Optional, so Java skips the email code below.
     */
    private void deliver(String email) {
        try {
            // The database transaction commits before we contact SMTP.
            // This releases the account lock even if the mail server takes a long time to reply.
            passwords.issueReset(email).ifPresent(link -> {
                SimpleMailMessage message = new SimpleMailMessage();
                message.setFrom(from);
                message.setTo(link.recipient());
                message.setSubject("Reset your AuthLab password");
                // The browser keeps the part after # out of the initial page request.
                // The reset page reads the token and submits it with the new password.
                message.setText("""
                        Follow this link to choose a new AuthLab password within %d minutes.

                        %s/reset-password#token=%s

                        Only the latest link works. If you did not request this, ignore this email.
                        """.formatted(PasswordService.LINK_LIFETIME.toMinutes(), origin, link.token()));
                mail.send(message);
            });
        } catch (RuntimeException exception) {
            // Mail errors can include private details such as the recipient's address.
            // Log only the error type to keep those details out of the logs.
            LOG.error("Password recovery failed ({})", exception.getClass().getSimpleName());
        }
    }
}
