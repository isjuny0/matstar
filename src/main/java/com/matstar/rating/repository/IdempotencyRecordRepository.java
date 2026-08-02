package com.matstar.rating.repository;

import com.matstar.rating.entity.IdempotencyRecordEntity;
import com.matstar.rating.entity.IdempotencyRecordId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecordEntity, IdempotencyRecordId> {

    Optional<IdempotencyRecordEntity> findByIdUserIdAndIdIdempotencyKey(Long userId, String idempotencyKey);

    @Modifying
    @Query(value = """
            MERGE INTO idempotency_records AS target
            USING (
                VALUES (
                    :userId,
                    :idempotencyKey,
                    :requestHash,
                    NULL,
                    CAST(:expiresAt AS TIMESTAMP WITH TIME ZONE),
                    CAST(:createdAt AS TIMESTAMP WITH TIME ZONE)
                )
            ) AS source (user_id, idempotency_key, request_hash, response_body, expires_at, created_at)
            ON target.user_id = source.user_id
                AND target.idempotency_key = source.idempotency_key
            WHEN NOT MATCHED THEN
                INSERT (user_id, idempotency_key, request_hash, response_body, expires_at, created_at)
                VALUES (
                    source.user_id,
                    source.idempotency_key,
                    source.request_hash,
                    source.response_body,
                    source.expires_at,
                    source.created_at
                )
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("userId") Long userId,
            @Param("idempotencyKey") String idempotencyKey,
            @Param("requestHash") String requestHash,
            @Param("expiresAt") Instant expiresAt,
            @Param("createdAt") Instant createdAt
    );

    long deleteByIdUserId(Long userId);

    long deleteByExpiresAtBefore(Instant expiresAt);
}
