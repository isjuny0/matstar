package com.matstar.auth.token.repository;

import com.matstar.auth.token.entity.RefreshTokenEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshTokenEntity, Long> {

    Optional<RefreshTokenEntity> findByTokenHash(String tokenHash);

    long countByProfileIdAndRevokedAtIsNull(Long profileId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select token from RefreshTokenEntity token where token.tokenHash = :tokenHash")
    Optional<RefreshTokenEntity> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    @Query("""
            select token.id
              from RefreshTokenEntity token
             where (token.revokedAt is not null and token.revokedAt < :retentionCutoff)
                or token.expiresAt < :retentionCutoff
             order by token.id
            """)
    List<Long> findIdsEligibleForCleanup(@Param("retentionCutoff") Instant retentionCutoff, Pageable pageable);

    @Modifying
    @Query("delete from RefreshTokenEntity token where token.id in :tokenIds")
    int deleteByIdIn(@Param("tokenIds") List<Long> tokenIds);

    @Modifying
    @Query("""
            update RefreshTokenEntity token
               set token.revokedAt = :revokedAt
             where token.profile.id = :profileId
               and token.revokedAt is null
            """)
    int revokeActiveByProfileId(
            @Param("profileId") Long profileId,
            @Param("revokedAt") Instant revokedAt
    );

    @Modifying
    @Query("""
            update RefreshTokenEntity token
               set token.revokedAt = :revokedAt
             where token.tokenHash = :tokenHash
               and token.revokedAt is null
            """)
    int revokeIfActiveByTokenHash(
            @Param("tokenHash") String tokenHash,
            @Param("revokedAt") Instant revokedAt
    );

}
