package com.matstar.restaurant.entity;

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
import com.matstar.restaurant.support.RestaurantCategoryNormalizer;

import java.time.Instant;

@Entity
@Table(name = "restaurants")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RestaurantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String provider;

    @Column(name = "provider_place_id", nullable = false, length = 100)
    private String providerPlaceId;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(length = 80)
    private String category;

    @Column(name = "category_key", length = 30)
    private String categoryKey;

    @Column(length = 300)
    private String address;

    @Column(name = "cadastral_address", length = 300)
    private String cadastralAddress;

    @Column(nullable = false)
    private Double latitude;

    @Column(nullable = false)
    private Double longitude;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public RestaurantEntity(
            String provider,
            String providerPlaceId,
            String name,
            String category,
            String address,
            Double latitude,
            Double longitude
    ) {
        this(provider, providerPlaceId, name, category, address, null, latitude, longitude);
    }

    public RestaurantEntity(
            String provider,
            String providerPlaceId,
            String name,
            String category,
            String address,
            String cadastralAddress,
            Double latitude,
            Double longitude
    ) {
        this.provider = provider;
        this.providerPlaceId = providerPlaceId;
        this.name = name;
        this.category = RestaurantCategoryNormalizer.normalizeDisplayCategory(category);
        this.categoryKey = RestaurantCategoryNormalizer.normalizeCategoryKey(category);
        this.address = address;
        this.cadastralAddress = cadastralAddress;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
    }

    public void updateFrom(
            String name,
            String category,
            String address,
            String cadastralAddress,
            Double latitude,
            Double longitude
    ) {
        this.name = name;
        this.category = RestaurantCategoryNormalizer.normalizeDisplayCategory(category);
        this.categoryKey = RestaurantCategoryNormalizer.normalizeCategoryKey(category);
        this.address = address;
        this.cadastralAddress = cadastralAddress;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public void markUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
