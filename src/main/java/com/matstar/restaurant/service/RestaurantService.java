package com.matstar.restaurant.service;

import com.matstar.restaurant.api.dto.RestaurantResponse;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.core.task.TaskExecutor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Service
public class RestaurantService {

    private static final Logger log = LoggerFactory.getLogger(RestaurantService.class);
    private static final double EARTH_RADIUS_METERS = 6_371_000.0;
    private static final int DB_SEARCH_LIMIT = 200;
    private static final Duration STALE_AFTER = Duration.ofDays(7);
    private static final Duration REFRESH_THROTTLE = Duration.ofHours(24);

    private final RestaurantRepository restaurantRepository;
    private final KakaoLocalRestaurantClient kakaoLocalRestaurantClient;
    private final RestaurantRefreshService restaurantRefreshService;
    private final TaskExecutor taskExecutor;
    private final ConcurrentMap<String, Instant> lastRefreshAt = new ConcurrentHashMap<>();
    private final Set<String> inFlightRefreshKeys = ConcurrentHashMap.newKeySet();

    public RestaurantService(
            RestaurantRepository restaurantRepository,
            KakaoLocalRestaurantClient kakaoLocalRestaurantClient,
            RestaurantRefreshService restaurantRefreshService,
            @Qualifier("restaurantRefreshTaskExecutor") TaskExecutor taskExecutor
    ) {
        this.restaurantRepository = restaurantRepository;
        this.kakaoLocalRestaurantClient = kakaoLocalRestaurantClient;
        this.restaurantRefreshService = restaurantRefreshService;
        this.taskExecutor = taskExecutor;
    }

    public List<RestaurantResponse> findNearby(double latitude, double longitude, int radiusMeters, int limit) {
        validatePositive(radiusMeters);
        validatePositive(limit);
        List<RestaurantEntity> localResults = findNearbyEntities(latitude, longitude, radiusMeters, limit);
        if (localResults.isEmpty()) {
            refreshNearbyFromRemote(latitude, longitude, radiusMeters, limit);
            localResults = findNearbyEntities(latitude, longitude, radiusMeters, limit);
        } else if (isStale(localResults)) {
            scheduleRefresh(refreshKeyForNearby(latitude, longitude, radiusMeters, limit),
                    () -> refreshNearbyFromRemote(latitude, longitude, radiusMeters, limit));
        }
        return toResponses(localResults, latitude, longitude);
    }

    public List<RestaurantResponse> search(String query, Double latitude, Double longitude, int limit) {
        validateSearchQuery(query);
        validatePositive(limit);
        List<RestaurantEntity> localResults = findSearchEntities(query, latitude, longitude, limit);
        if (localResults.isEmpty()) {
            refreshSearchFromRemote(query, latitude, longitude, limit);
            localResults = findSearchEntities(query, latitude, longitude, limit);
        } else if (isStale(localResults)) {
            scheduleRefresh(refreshKeyForSearch(query, latitude, longitude, limit),
                    () -> refreshSearchFromRemote(query, latitude, longitude, limit));
        }
        return toResponses(localResults, latitude, longitude);
    }

    private List<RestaurantEntity> findNearbyEntities(double latitude, double longitude, int radiusMeters, int limit) {
        BoundingBox boundingBox = BoundingBox.of(latitude, longitude, radiusMeters);
        return restaurantRepository.findAllByLatitudeBetweenAndLongitudeBetween(
                        boundingBox.minimumLatitude(),
                        boundingBox.maximumLatitude(),
                        boundingBox.minimumLongitude(),
                        boundingBox.maximumLongitude()
                ).stream()
                .filter(restaurant -> distanceMeters(latitude, longitude, restaurant) <= radiusMeters)
                .sorted(Comparator.<RestaurantEntity, Long>comparing(restaurant -> distanceMeters(latitude, longitude, restaurant))
                        .thenComparing(RestaurantEntity::getName))
                .limit(limit)
                .toList();
    }

    private List<RestaurantEntity> findSearchEntities(String query, Double latitude, Double longitude, int limit) {
        String normalizedQuery = query.trim();
        return restaurantRepository.findByNameContainingIgnoreCase(
                        normalizedQuery,
                        PageRequest.of(0, Math.max(limit, DB_SEARCH_LIMIT))
                ).stream()
                .sorted(Comparator.comparing((RestaurantEntity restaurant) -> distanceMeters(latitude, longitude, restaurant),
                                Comparator.nullsLast(Long::compareTo))
                        .thenComparing(RestaurantEntity::getName))
                .limit(limit)
                .toList();
    }

    private void refreshNearbyFromRemote(double latitude, double longitude, int radiusMeters, int limit) {
        restaurantRefreshService.syncFetchedRestaurants(
                kakaoLocalRestaurantClient.searchNearby(latitude, longitude, radiusMeters, limit)
        );
    }

    private void refreshSearchFromRemote(String query, Double latitude, Double longitude, int limit) {
        restaurantRefreshService.syncFetchedRestaurants(
                kakaoLocalRestaurantClient.searchByKeyword(query, latitude, longitude, limit)
        );
    }

    private List<RestaurantResponse> toResponses(List<RestaurantEntity> restaurants, Double latitude, Double longitude) {
        return restaurants.stream()
                .map(restaurant -> toResponse(restaurant, latitude, longitude))
                .toList();
    }

    private RestaurantResponse toResponse(RestaurantEntity restaurant, Double latitude, Double longitude) {
        Long distanceMeters = distanceMeters(latitude, longitude, restaurant);
        return new RestaurantResponse(
                restaurant.getId(),
                restaurant.getProvider(),
                restaurant.getName(),
                restaurant.getCategory(),
                restaurant.getAddress(),
                restaurant.getLatitude(),
                restaurant.getLongitude(),
                distanceMeters
        );
    }

    private Long distanceMeters(Double latitude, Double longitude, RestaurantEntity restaurant) {
        if (latitude == null || longitude == null) {
            return null;
        }
        return Math.round(haversineMeters(latitude, longitude, restaurant.getLatitude(), restaurant.getLongitude()));
    }

    private boolean isStale(List<RestaurantEntity> restaurants) {
        Instant cutoff = Instant.now().minus(STALE_AFTER);
        return restaurants.stream()
                .map(RestaurantEntity::getUpdatedAt)
                .anyMatch(updatedAt -> updatedAt == null || updatedAt.isBefore(cutoff));
    }

    private void scheduleRefresh(String refreshKey, Runnable refreshAction) {
        Instant now = Instant.now();
        Instant lastRefresh = lastRefreshAt.get(refreshKey);
        if (lastRefresh != null && lastRefresh.plus(REFRESH_THROTTLE).isAfter(now)) {
            return;
        }
        if (!inFlightRefreshKeys.add(refreshKey)) {
            return;
        }
        try {
            taskExecutor.execute(() -> {
                try {
                    refreshAction.run();
                } finally {
                    inFlightRefreshKeys.remove(refreshKey);
                }
            });
            lastRefreshAt.put(refreshKey, now);
        } catch (RuntimeException ex) {
            inFlightRefreshKeys.remove(refreshKey);
            log.warn("Failed to schedule restaurant refresh for key={}", refreshKey, ex);
        }
    }

    private String refreshKeyForNearby(double latitude, double longitude, int radiusMeters, int limit) {
        return "nearby:" + normalizeCoordinate(latitude) + ':' + normalizeCoordinate(longitude) + ':' + radiusMeters + ':' + limit;
    }

    private String refreshKeyForSearch(String query, Double latitude, Double longitude, int limit) {
        return "search:" + query.trim() + ':' + normalizeCoordinate(latitude) + ':' + normalizeCoordinate(longitude) + ':' + limit;
    }

    private String normalizeCoordinate(Double coordinate) {
        if (coordinate == null) {
            return "null";
        }
        return String.format(Locale.ROOT, "%.4f", Math.round(coordinate * 10_000.0) / 10_000.0);
    }

    private void validateSearchQuery(String query) {
        if (!StringUtils.hasText(query)) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }

    private void validatePositive(int value) {
        if (value < 1) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }

    private double haversineMeters(double latitude1, double longitude1, double latitude2, double longitude2) {
        double deltaLatitude = Math.toRadians(latitude2 - latitude1);
        double deltaLongitude = Math.toRadians(longitude2 - longitude1);
        double a = Math.pow(Math.sin(deltaLatitude / 2), 2)
                + Math.cos(Math.toRadians(latitude1))
                * Math.cos(Math.toRadians(latitude2))
                * Math.pow(Math.sin(deltaLongitude / 2), 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_METERS * c;
    }

    private record BoundingBox(
            double minimumLatitude,
            double maximumLatitude,
            double minimumLongitude,
            double maximumLongitude
    ) {
        private static BoundingBox of(double latitude, double longitude, int radiusMeters) {
            double latitudeDelta = radiusMeters / 111_320.0;
            double longitudeScale = Math.cos(Math.toRadians(latitude));
            double longitudeDelta = longitudeScale == 0.0
                    ? 180.0
                    : radiusMeters / (111_320.0 * Math.abs(longitudeScale));
            return new BoundingBox(
                    latitude - latitudeDelta,
                    latitude + latitudeDelta,
                    longitude - longitudeDelta,
                    longitude + longitudeDelta
            );
        }
    }
}
