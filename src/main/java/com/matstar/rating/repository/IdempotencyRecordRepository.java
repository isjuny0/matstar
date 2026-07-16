package com.matstar.rating.repository;

import com.matstar.rating.entity.IdempotencyRecordEntity;
import com.matstar.rating.entity.IdempotencyRecordId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecordEntity, IdempotencyRecordId> {

    Optional<IdempotencyRecordEntity> findByIdUserIdAndIdIdempotencyKey(Long userId, String idempotencyKey);

    long deleteByIdUserId(Long userId);

    long deleteByExpiresAtBefore(Instant expiresAt);
}
