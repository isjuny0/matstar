package com.matstar.feed.entity;

import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.feed.domain.FriendActivityType;
import com.matstar.rating.entity.RatingEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "friend_activities")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FriendActivityEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_profile_id", nullable = false)
    private ProfileEntity actorProfile;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private FriendActivityType type;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rating_id")
    private RatingEntity rating;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    private FriendActivityEntity(ProfileEntity actorProfile, FriendActivityType type, RatingEntity rating) {
        this.actorProfile = actorProfile;
        this.type = type;
        this.rating = rating;
    }

    public static FriendActivityEntity ratingCreated(RatingEntity rating) {
        return new FriendActivityEntity(rating.getProfile(), FriendActivityType.RATING_CREATED, rating);
    }

    public static FriendActivityEntity friendConnected(ProfileEntity actorProfile) {
        return new FriendActivityEntity(actorProfile, FriendActivityType.FRIEND_CONNECTED, null);
    }

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
