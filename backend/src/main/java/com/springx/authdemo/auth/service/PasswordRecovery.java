package com.springx.authdemo.auth.service;

import java.net.URI;
import java.util.regex.Pattern;

import jakarta.mail.AuthenticationFailedException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Handles "Forgot password" requests. Wait for SMTP before returning so delivery
 * does not depend on a worker running after the HTTP response.
 * The password changes only when the user submits a valid token and a new password.
 */
@Service
public class PasswordRecovery {

    private static final Logger LOG = LoggerFactory.getLogger(PasswordRecovery.class);

    private static final Pattern SMTP_REPLY = Pattern.compile(
            "^([45]\\d{2})(?:[ -]([45]\\.\\d{1,3}\\.\\d{1,3}))?(?=\\s|$|-)");

    private final AuthRateLimiter limiter;
    private final PasswordService passwords;
    private final JavaMailSender mail;
    private final String from;
    private final String origin;

    public PasswordRecovery(AuthRateLimiter limiter, PasswordService passwords,
            JavaMailSender mail,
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
        deliver(email);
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
            // Log only the error type and numeric SMTP status codes.
            LOG.error("Password recovery failed ({}) smtpStatus={}",
                    exception.getClass().getSimpleName(), smtpStatus(exception));
        }
    }

    // Only allow numeric status codes from the provider. Never log the full reply.
    static String smtpStatus(Throwable cause) {
        for (int depth = 0; cause != null && depth < 8; depth++, cause = cause.getCause()) {
            if (cause instanceof AuthenticationFailedException && cause.getMessage() != null) {
                var match = SMTP_REPLY.matcher(cause.getMessage());
                if (match.find()) {
                    return match.group(2) == null ? match.group(1) : match.group(1) + " " + match.group(2);
                }
            }
        }
        return "unavailable";
    }
}
