package com.matstar.auth.login.service;

import com.matstar.auth.login.service.AppleRevocationTaskStore.ClaimedAppleRevocationTask;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
public class AppleRevocationTaskService {

    private static final Duration PROCESSING_TIMEOUT = Duration.ofMinutes(5);
    private static final int MAX_ATTEMPTS = 10;

    private final AppleRevocationTaskStore appleRevocationTaskStore;
    private final AppleAuthorizationService appleAuthorizationService;
    private final AppleRefreshTokenCipher appleRefreshTokenCipher;

    public void process(Long taskId) {
        Instant now = Instant.now();
        ClaimedAppleRevocationTask task = appleRevocationTaskStore.claim(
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
            appleRevocationTaskStore.markFailed(task.taskId(), failureType(ex));
            log.error("Apple authorization revocation task cannot decrypt its refresh token: taskId={}", task.taskId(), ex);
            return;
        }

        try {
            appleAuthorizationService.revokeRefreshToken(refreshToken);
            appleRevocationTaskStore.complete(task.taskId());
        } catch (RuntimeException ex) {
            handleRevocationFailure(task, now, ex);
        }
    }

    public void retryDueTasks() {
        Instant now = Instant.now();
        appleRevocationTaskStore.recoverExpiredProcessingTasks(now);
        appleRevocationTaskStore.findReadyTaskIds(now).forEach(this::process);
    }

    private void handleRevocationFailure(ClaimedAppleRevocationTask task, Instant now, RuntimeException ex) {
        if (task.attemptCount() >= MAX_ATTEMPTS) {
            appleRevocationTaskStore.markFailed(task.taskId(), failureType(ex));
            log.error("Apple authorization revocation task failed permanently: taskId={}, attempts={}",
                    task.taskId(), task.attemptCount(), ex);
            return;
        }

        appleRevocationTaskStore.scheduleRetry(
                task.taskId(),
                now.plus(retryDelay(task.attemptCount())),
                failureType(ex)
        );
        log.warn("Apple authorization revocation task will be retried: taskId={}, attempts={}",
                task.taskId(), task.attemptCount(), ex);
    }

    private Duration retryDelay(int attemptCount) {
        long minutes = 1L << Math.min(attemptCount - 1, 6);
        return Duration.ofMinutes(Math.min(minutes, 60));
    }

    private String failureType(RuntimeException ex) {
        return ex.getClass().getSimpleName();
    }
}
