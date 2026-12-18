package com.springx.authdemo.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Creates a fingerprint (called a hash) of a refresh token, password reset token or email address.
 *
 * <p>For example, when we email a password reset link, we save only the token's hash in the
 * database. When the user submits the token from the link, we hash it again to find the account.
 * Someone who reads the database cannot use the stored hash itself to reset the password.
 *
 * <p>The rate limiter uses an email's hash to count repeated requests for the same address
 * without putting the address itself in the counter key.
 */
final class CredentialDigest {

    // Services call CredentialDigest.sha256(token) directly, so they never need an instance.
    private CredentialDigest() {
    }

    /**
     * Returns the same 64 hexadecimal characters every time we hash the same input.
     * We use Argon2id for passwords because SHA-256 lets attackers test guesses very quickly.
     */
    static String sha256(String value) {
        try {
            // Each call gets its own digest so simultaneous requests cannot mix their data.
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }
}
