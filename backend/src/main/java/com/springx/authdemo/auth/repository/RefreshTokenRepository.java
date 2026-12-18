package com.springx.authdemo.auth.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.springx.authdemo.auth.entity.RefreshToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    @Query("select t.userId from RefreshToken t where t.tokenHash = :hash")
    Optional<Long> findOwner(String hash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from RefreshToken t where t.userId = :userId and t.tokenHash = :hash")
    Optional<RefreshToken> lockOwnedToken(Long userId, String hash);

    @Modifying
    @Query("update RefreshToken t set t.revokedAt = :now where t.userId = :userId and t.revokedAt is null")
    int revokeAll(Long userId, Instant now);

    @Modifying
    @Query("""
            update RefreshToken t set t.revokedAt = :now
            where t.userId = :userId and t.familyId = :familyId and t.revokedAt is null
            """)
    int revokeFamily(Long userId, UUID familyId, Instant now);
}
