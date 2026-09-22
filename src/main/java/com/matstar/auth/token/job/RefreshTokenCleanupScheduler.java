package com.matstar.auth.token.job;

import com.matstar.auth.token.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Component
@RequiredArgsConstructor
public class RefreshTokenCleanupScheduler {

    private static final Duration RETENTION_PERIOD = Duration.ofHours(24);
    private static final int CLEANUP_BATCH_SIZE = 1_000;

    private final RefreshTokenRepository refreshTokenRepository;

    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void cleanupExpiredOrRevokedTokens() {
        Instant retentionCutoff = Instant.now().minus(RETENTION_PERIOD);
        List<Long> tokenIds = refreshTokenRepository.findIdsEligibleForCleanup(
                retentionCutoff,
                PageRequest.of(0, CLEANUP_BATCH_SIZE)
        );
        if (!tokenIds.isEmpty()) {
            refreshTokenRepository.deleteByIdIn(tokenIds);
        }
    }
}
