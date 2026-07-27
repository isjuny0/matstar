package com.matstar.rating.entity;

import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.restaurant.entity.RestaurantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(
        name = "ratings",
        uniqueConstraints = @UniqueConstraint(name = "uk_ratings_user_restaurant", columnNames = {"user_id", "restaurant_id"})
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RatingEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private ProfileEntity profile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "restaurant_id", nullable = false)
    private RestaurantEntity restaurant;

    @Column(nullable = false, precision = 2, scale = 1)
    private BigDecimal score;

    @Column(length = 100)
    private String review;

    @Column(name = "visited_at", nullable = false)
    private Instant visitedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public RatingEntity(
            ProfileEntity profile,
            RestaurantEntity restaurant,
            BigDecimal score,
            String review,
            Instant visitedAt
    ) {
        this.profile = profile;
        this.restaurant = restaurant;
        this.score = score;
        this.review = review;
        this.visitedAt = visitedAt;
    }

    public void updateFrom(BigDecimal score, String review) {
        this.score = score;
        this.review = review;
    }

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (visitedAt == null) {
            visitedAt = now;
        }
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }
}
