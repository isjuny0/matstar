package com.matstar.restaurant.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.matstar.restaurant.api.dto.RestaurantPreviewResponse;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.function.Supplier;

@Service
public class RestaurantSearchCacheService {

    private static final Duration TTL = Duration.ofMinutes(5);
    private static final long MAXIMUM_SIZE = 1_000L;

    private final Cache<CacheKey, List<RestaurantPreviewResponse>> cache = Caffeine.newBuilder()
            .expireAfterWrite(TTL)
            .maximumSize(MAXIMUM_SIZE)
            .build();

    public List<RestaurantPreviewResponse> findNearby(
            double latitude,
            double longitude,
            int radiusMeters,
            int limit,
            Supplier<List<RestaurantPreviewResponse>> loader
    ) {
        return get(new CacheKey("nearby", null, normalizeCoordinate(latitude), normalizeCoordinate(longitude), radiusMeters, limit), loader);
    }

    public List<RestaurantPreviewResponse> search(
            String query,
            Double latitude,
            Double longitude,
            int limit,
            Supplier<List<RestaurantPreviewResponse>> loader
    ) {
        return get(new CacheKey("search", normalizeQuery(query), normalizeCoordinate(latitude), normalizeCoordinate(longitude), null, limit), loader);
    }

    public void clear() {
        cache.invalidateAll();
    }

    private List<RestaurantPreviewResponse> get(CacheKey key, Supplier<List<RestaurantPreviewResponse>> loader) {
        return cache.get(key, ignored -> List.copyOf(loader.get()));
    }

    private String normalizeQuery(String query) {
        return query == null ? null : query.trim().toLowerCase(Locale.ROOT);
    }

    private Double normalizeCoordinate(Double coordinate) {
        if (coordinate == null) {
            return null;
        }
        return BigDecimal.valueOf(coordinate)
                .setScale(3, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private record CacheKey(
            String type,
            String query,
            Double latitude,
            Double longitude,
            Integer radiusMeters,
            int limit
    ) {
    }
}
