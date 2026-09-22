package com.matstar.auth.login.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "apple_revocation_tasks")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AppleRevocationTaskEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "encrypted_refresh_token", nullable = false, columnDefinition = "TEXT")
    private String encryptedRefreshToken;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AppleRevocationTaskStatus status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "processing_until")
    private Instant processingUntil;

    @Column(name = "last_error", length = 100)
    private String lastError;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public AppleRevocationTaskEntity(String encryptedRefreshToken, Instant nextAttemptAt) {
        this.encryptedRefreshToken = encryptedRefreshToken;
        this.status = AppleRevocationTaskStatus.PENDING;
        this.nextAttemptAt = nextAttemptAt;
    }

    public void claim(Instant processingUntil) {
        status = AppleRevocationTaskStatus.PROCESSING;
        this.processingUntil = processingUntil;
        attemptCount++;
    }

    public void scheduleRetry(Instant nextAttemptAt, String lastError) {
        status = AppleRevocationTaskStatus.PENDING;
        this.nextAttemptAt = nextAttemptAt;
        processingUntil = null;
        this.lastError = lastError;
    }

    public void markFailed(String lastError) {
        status = AppleRevocationTaskStatus.FAILED;
        processingUntil = null;
        this.lastError = lastError;
    }

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }
}
