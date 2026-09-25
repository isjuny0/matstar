package com.matstar.auth.login.service;

import com.matstar.auth.account.domain.AppleConnectionStatus;
import com.matstar.auth.login.domain.AppleRevocationException;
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
    private static final int MAX_ATTEMPTS = 3;
    private static final List<Duration> RETRY_DELAYS = List.of(
            Duration.ofMinutes(5),
            Duration.ofMinutes(30)
    );

    private final AppleRevocationTaskStateService appleRevocationTaskStateService;
    private final AppleAuthorizationService appleAuthorizationService;
    private final AppleRefreshTokenCipher appleRefreshTokenCipher;

    public AppleConnectionStatus processReadyTask(Long taskId) {
        Instant now = Instant.now();
        ClaimedAppleRevocationTask task = appleRevocationTaskStateService.claim(
                        taskId,
                        now,
                        now.plus(PROCESSING_TIMEOUT)
                )
                .orElse(null);
        if (task == null) {
            return AppleConnectionStatus.RETRYING;
        }

        String refreshToken;
        try {
            refreshToken = appleRefreshTokenCipher.decrypt(task.encryptedRefreshToken());
        } catch (RuntimeException ex) {
            appleRevocationTaskStateService.discard(task.taskId());
            log.error("Apple authorization revocation abandoned: taskId={}, reason={}", task.taskId(), failureType(ex));
            return AppleConnectionStatus.MANUAL_REQUIRED;
        }

        try {
            appleAuthorizationService.revokeRefreshToken(refreshToken);
            appleRevocationTaskStateService.complete(task.taskId());
            return AppleConnectionStatus.REVOKED;
        } catch (RuntimeException ex) {
            return handleRevocationFailure(task, now, ex);
        }
    }

    public void retryDueTasks() {
        Instant now = Instant.now();
        appleRevocationTaskStateService.recoverExpiredProcessingTasks(now);
        appleRevocationTaskStateService.findReadyTaskIds(now).forEach(this::processReadyTask);
    }

    private AppleConnectionStatus handleRevocationFailure(ClaimedAppleRevocationTask task, Instant now, RuntimeException ex) {
        boolean retryable = ex instanceof AppleRevocationException failure && failure.retryable();
        if (!retryable || task.attemptCount() >= MAX_ATTEMPTS) {
            appleRevocationTaskStateService.discard(task.taskId());
            log.error("Apple authorization revocation abandoned: taskId={}, attempts={}, reason={}",
                    task.taskId(), task.attemptCount(), failureType(ex));
            return AppleConnectionStatus.MANUAL_REQUIRED;
        }

        appleRevocationTaskStateService.scheduleRetry(
                task.taskId(),
                now.plus(retryDelay(task.attemptCount())),
                failureType(ex)
        );
        log.warn("Apple authorization revocation scheduled for retry: taskId={}, attempts={}, reason={}",
                task.taskId(), task.attemptCount(), failureType(ex));
        return AppleConnectionStatus.RETRYING;
    }

    private Duration retryDelay(int attemptCount) {
        return RETRY_DELAYS.get(Math.min(attemptCount - 1, RETRY_DELAYS.size() - 1));
    }

    private String failureType(RuntimeException ex) {
        if (ex instanceof AppleRevocationException failure) {
            return failure.reason();
        }
        return ex.getClass().getSimpleName();
    }
}
