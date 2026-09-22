package com.matstar.auth.login.service;

import com.matstar.auth.login.entity.AppleRevocationTaskEntity;
import com.matstar.auth.login.entity.AppleRevocationTaskStatus;
import com.matstar.auth.login.repository.AppleRevocationTaskRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AppleRevocationTaskStateService {

    private static final int RETRY_BATCH_SIZE = 100;

    private final AppleRevocationTaskRepository appleRevocationTaskRepository;

    @Transactional
    public Long enqueue(String encryptedRefreshToken) {
        AppleRevocationTaskEntity task = appleRevocationTaskRepository.save(
                new AppleRevocationTaskEntity(encryptedRefreshToken, Instant.now())
        );
        return task.getId();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<ClaimedAppleRevocationTask> claim(Long taskId, Instant now, Instant processingUntil) {
        return appleRevocationTaskRepository.findByIdForUpdate(taskId)
                .filter(task -> task.getStatus() == AppleRevocationTaskStatus.PENDING)
                .filter(task -> !task.getNextAttemptAt().isAfter(now))
                .map(task -> {
                    task.claim(processingUntil);
                    return new ClaimedAppleRevocationTask(
                            task.getId(),
                            task.getEncryptedRefreshToken(),
                            task.getAttemptCount()
                    );
                });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void complete(Long taskId) {
        appleRevocationTaskRepository.findByIdForUpdate(taskId)
                .filter(task -> task.getStatus() == AppleRevocationTaskStatus.PROCESSING)
                .ifPresent(appleRevocationTaskRepository::delete);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void scheduleRetry(Long taskId, Instant nextAttemptAt, String lastError) {
        appleRevocationTaskRepository.findByIdForUpdate(taskId)
                .filter(task -> task.getStatus() == AppleRevocationTaskStatus.PROCESSING)
                .ifPresent(task -> task.scheduleRetry(nextAttemptAt, lastError));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(Long taskId, String lastError) {
        appleRevocationTaskRepository.findByIdForUpdate(taskId)
                .filter(task -> task.getStatus() == AppleRevocationTaskStatus.PROCESSING)
                .ifPresent(task -> task.markFailed(lastError));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recoverExpiredProcessingTasks(Instant now) {
        appleRevocationTaskRepository.findExpiredProcessingTasksForUpdate(
                        AppleRevocationTaskStatus.PROCESSING,
                        now
                )
                .forEach(task -> task.scheduleRetry(now, "PROCESSING_TIMEOUT"));
    }

    @Transactional(readOnly = true)
    public List<Long> findReadyTaskIds(Instant now) {
        return appleRevocationTaskRepository.findIdsReadyForProcessing(
                AppleRevocationTaskStatus.PENDING,
                now,
                PageRequest.of(0, RETRY_BATCH_SIZE)
        );
    }

    public record ClaimedAppleRevocationTask(
            Long taskId,
            String encryptedRefreshToken,
            int attemptCount
    ) {
    }
}
