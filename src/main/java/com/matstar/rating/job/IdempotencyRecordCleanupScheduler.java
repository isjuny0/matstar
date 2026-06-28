package com.matstar.rating.job;

import com.matstar.rating.repository.IdempotencyRecordRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
@RequiredArgsConstructor
public class IdempotencyRecordCleanupScheduler {

    private final IdempotencyRecordRepository idempotencyRecordRepository;

    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void cleanupExpiredRecords() {
        idempotencyRecordRepository.deleteByExpiresAtBefore(Instant.now());
    }
}
