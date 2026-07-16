package com.matstar.friend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "invite_links")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InviteLinkEntity {

    private static final int DEFAULT_MAX_USES = 10;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "inviter_id", nullable = false)
    private Long inviterId;

    @Column(nullable = false, length = 120, unique = true)
    private String token;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "use_count", nullable = false)
    private int useCount;

    @Column(name = "max_uses", nullable = false)
    private int maxUses;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public InviteLinkEntity(Long inviterId, String token, Instant expiresAt, int maxUses) {
        this.inviterId = inviterId;
        this.token = token;
        this.expiresAt = expiresAt;
        this.maxUses = maxUses;
    }

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (maxUses <= 0) {
            maxUses = DEFAULT_MAX_USES;
        }
        if (useCount < 0) {
            useCount = 0;
        }
    }

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public boolean isExhausted() {
        return useCount >= maxUses;
    }

    public boolean isUsable(Instant now) {
        return !isRevoked() && !isExpired(now) && !isExhausted();
    }

    public void incrementUseCount() {
        this.useCount++;
    }

    public void revoke(Instant now) {
        if (revokedAt == null) {
            revokedAt = now;
        }
    }
}
