package com.springx.authdemo.user.entity;

import java.time.Instant;

import jakarta.persistence.*;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "email", nullable = false)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "display_name", length = 100)
    private String displayName;

    @Column(name = "timezone", nullable = false, length = 100)
    private String timezone;

    @Column(name = "password_version")
    private long passwordVersion;

    @Column(name = "reset_token_hash")
    private String resetTokenHash;

    @Column(name = "reset_expires_at")
    private Instant resetExpiresAt;

    @Column(name = "enabled")
    private boolean enabled = true;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    protected User() {
    }

    public User(String email, String passwordHash, String displayName, String timezone, Instant createdAt) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.timezone = timezone;
        this.createdAt = createdAt;
    }

    public void updateProfile(String displayName, String timezone, Instant now) {
        this.displayName = displayName;
        this.timezone = timezone;
        this.updatedAt = now;
    }

    public long getPasswordVersion() {
        return passwordVersion;
    }

    public void requestReset(String hash, Instant expiresAt) {
        resetTokenHash = hash;
        resetExpiresAt = expiresAt;
    }

    public boolean acceptsReset(String hash, Instant now) {
        return enabled && hash.equals(resetTokenHash) && now.isBefore(resetExpiresAt);
    }

    public void replacePassword(String hash, Instant now) {
        passwordHash = hash;
        passwordVersion++;
        resetTokenHash = null;
        resetExpiresAt = null;
        updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getTimezone() {
        return timezone;
    }

    public boolean isEnabled() {
        return enabled;
    }
}
