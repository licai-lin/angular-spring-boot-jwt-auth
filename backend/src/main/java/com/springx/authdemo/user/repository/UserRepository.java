package com.springx.authdemo.user.repository;

import java.util.Optional;

import com.springx.authdemo.user.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/**
 * Spring Data JPA creates the code that implements this interface at runtime.
 * That is why the methods below have no bodies.
 *
 * <p>{@code JpaRepository<User, Long>} gives us methods like save and findById.
 * {@code User} is the Java class mapped to the users table, and {@code Long}
 * is the type of its ID.
 */
public interface UserRepository extends JpaRepository<User, Long> {

    // @Query uses JPQL, a query language that refers to Java entities and their fields.
    // "u" stands for a User, and :email takes the value of the email argument.
    // Calling lower() on both sides lets "Alice@example.com" match "alice@example.com".
    // Optional<User> holds the matching user or is empty if no account matches.
    @Query("select u from User u where lower(u.email) = lower(:email)")
    Optional<User> findByLoginEmail(String email);

    // The ID is unique, so count(u) can only be 0 or 1. The case expression
    // turns that count into true if all three conditions match, or false otherwise.
    // Changing the password increases the version, so older access tokens fail this check.
    @Query("""
            select case when count(u) > 0 then true else false end
            from User u
            where u.id = :id
              and u.enabled = true
              and u.passwordVersion = :passwordVersion
            """)
    boolean existsByIdAndEnabledTrueAndPasswordVersion(Long id, long passwordVersion);

    // All three @Lock methods ask the database to lock the matching row.
    // Other transactions must wait to update it until this transaction commits or rolls back.
    // Here, the service looks up the reset token by its hash and can safely check
    // expiry and clear the token before another request can use the same link.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.resetTokenHash = :hash")
    Optional<User> lockByResetHash(String hash);

    // Issuing a new reset link replaces the previous token hash, so this email
    // lookup needs a write lock even though the query itself only reads the user.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where lower(u.email) = lower(:email)")
    Optional<User> lockByEmail(String email);

    // Services use this when they already know the user ID and need to prevent
    // conflicting changes, for example while updating a profile or changing a password.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> lockById(Long id);
}
