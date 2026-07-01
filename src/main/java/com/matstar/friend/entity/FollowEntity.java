package com.matstar.friend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "follows")
@IdClass(FollowId.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FollowEntity {

    public static final String ACCEPTED = "ACCEPTED";

    @Id
    @Column(name = "follower_id", nullable = false)
    private Long userId;

    @Id
    @Column(name = "following_id", nullable = false)
    private Long friendUserId;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public FollowEntity(Long userId, Long friendUserId, Instant acceptedAt) {
        this.userId = userId;
        this.friendUserId = friendUserId;
        this.status = ACCEPTED;
        this.acceptedAt = acceptedAt;
    }

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (status == null) {
            status = ACCEPTED;
        }
        if (acceptedAt == null && ACCEPTED.equals(status)) {
            acceptedAt = createdAt;
        }
    }
}
