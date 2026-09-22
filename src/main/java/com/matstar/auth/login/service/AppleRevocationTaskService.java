package com.matstar.auth.login.service;

import com.matstar.auth.login.service.AppleRevocationTaskStateService.ClaimedAppleRevocationTask;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class AppleRevocationTaskService {

    private static final Duration PROCESSING_TIMEOUT = Duration.ofMinutes(5);
    private static final int MAX_ATTEMPTS = 10;
    private static final List<Duration> RETRY_DELAYS = List.of(
            Duration.ofMinutes(1),
            Duration.ofMinutes(2),
            Duration.ofMinutes(4),
            Duration.ofMinutes(8),
            Duration.ofMinutes(16),
            Duration.ofMinutes(32),
            Duration.ofMinutes(60)
    );

    private final AppleRevocationTaskStateService appleRevocationTaskStateService;
    private final AppleAuthorizationService appleAuthorizationService;
    private final AppleRefreshTokenCipher appleRefreshTokenCipher;

    public void processReadyTask(Long taskId) {
        Instant now = Instant.now();
        ClaimedAppleRevocationTask task = appleRevocationTaskStateService.claim(
                        taskId,
                        now,
                        now.plus(PROCESSING_TIMEOUT)
                )
                .orElse(null);
        if (task == null) {
            return;
        }

        String refreshToken;
        try {
            refreshToken = appleRefreshTokenCipher.decrypt(task.encryptedRefreshToken());
        } catch (RuntimeException ex) {
            appleRevocationTaskStateService.markFailed(task.taskId(), failureType(ex));
            log.error("Apple authorization revocation task cannot decrypt its refresh token: taskId={}", task.taskId(), ex);
            return;
        }

        try {
            appleAuthorizationService.revokeRefreshToken(refreshToken);
            appleRevocationTaskStateService.complete(task.taskId());
        } catch (RuntimeException ex) {
            handleRevocationFailure(task, now, ex);
        }
    }

    public void retryDueTasks() {
        Instant now = Instant.now();
        appleRevocationTaskStateService.recoverExpiredProcessingTasks(now);
        appleRevocationTaskStateService.findReadyTaskIds(now).forEach(this::processReadyTask);
    }

    private void handleRevocationFailure(ClaimedAppleRevocationTask task, Instant now, RuntimeException ex) {
        if (task.attemptCount() >= MAX_ATTEMPTS) {
            appleRevocationTaskStateService.markFailed(task.taskId(), failureType(ex));
            log.error("Apple authorization revocation task failed permanently: taskId={}, attempts={}",
                    task.taskId(), task.attemptCount(), ex);
            return;
        }

        appleRevocationTaskStateService.scheduleRetry(
                task.taskId(),
                now.plus(retryDelay(task.attemptCount())),
                failureType(ex)
        );
        log.warn("Apple authorization revocation task will be retried: taskId={}, attempts={}",
                task.taskId(), task.attemptCount(), ex);
    }

    private Duration retryDelay(int attemptCount) {
        return RETRY_DELAYS.get(Math.min(attemptCount - 1, RETRY_DELAYS.size() - 1));
    }

    private String failureType(RuntimeException ex) {
        return ex.getClass().getSimpleName();
    }
}
