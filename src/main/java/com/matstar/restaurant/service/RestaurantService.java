package com.matstar.restaurant.service;

import com.matstar.restaurant.api.dto.RestaurantResponse;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class RestaurantService {

    private static final String KAKAO_PROVIDER = "KAKAO";
    private static final double EARTH_RADIUS_METERS = 6_371_000.0;
    private static final int DB_SEARCH_LIMIT = 200;

    private final RestaurantRepository restaurantRepository;
    private final KakaoLocalRestaurantClient kakaoLocalRestaurantClient;

    @Transactional
    public List<RestaurantResponse> findNearby(double latitude, double longitude, int radiusMeters, int limit) {
        List<RestaurantResponse> localResults = findNearbyFromDatabase(latitude, longitude, radiusMeters, limit);
        if (!localResults.isEmpty()) {
            return localResults;
        }

        refreshNearbyFromRemote(latitude, longitude, radiusMeters, limit);
        return findNearbyFromDatabase(latitude, longitude, radiusMeters, limit);
    }

    @Transactional
    public List<RestaurantResponse> search(String query, Double latitude, Double longitude, int limit) {
        List<RestaurantResponse> localResults = findByName(query, latitude, longitude, limit);
        if (!localResults.isEmpty()) {
            return localResults;
        }

        refreshSearchFromRemote(query, latitude, longitude, limit);
        return findByName(query, latitude, longitude, limit);
    }

    private List<RestaurantResponse> findNearbyFromDatabase(double latitude, double longitude, int radiusMeters, int limit) {
        BoundingBox boundingBox = BoundingBox.of(latitude, longitude, radiusMeters);
        return restaurantRepository.findAllByLatitudeBetweenAndLongitudeBetween(
                        boundingBox.minimumLatitude(),
                        boundingBox.maximumLatitude(),
                        boundingBox.minimumLongitude(),
                        boundingBox.maximumLongitude()
                ).stream()
                .map(restaurant -> toResponse(restaurant, latitude, longitude))
                .filter(response -> response.distanceMeters() != null && response.distanceMeters() <= radiusMeters)
                .sorted(Comparator.comparing(RestaurantResponse::distanceMeters).thenComparing(RestaurantResponse::name))
                .limit(limit)
                .toList();
    }

    private List<RestaurantResponse> findByName(String query, Double latitude, Double longitude, int limit) {
        String normalizedQuery = query.trim();
        return restaurantRepository.findByNameContainingIgnoreCase(
                        normalizedQuery,
                        PageRequest.of(0, Math.max(limit, DB_SEARCH_LIMIT))
                ).stream()
                .map(restaurant -> toResponse(restaurant, latitude, longitude))
                .sorted(Comparator.comparing(RestaurantResponse::distanceMeters, Comparator.nullsLast(Long::compareTo))
                        .thenComparing(RestaurantResponse::name))
                .limit(limit)
                .toList();
    }

    private void refreshNearbyFromRemote(double latitude, double longitude, int radiusMeters, int limit) {
        List<RestaurantEntity> fetchedRestaurants = kakaoLocalRestaurantClient.searchNearby(latitude, longitude, radiusMeters, limit);
        upsertAll(fetchedRestaurants);
    }

    private void refreshSearchFromRemote(String query, Double latitude, Double longitude, int limit) {
        List<RestaurantEntity> fetchedRestaurants = kakaoLocalRestaurantClient.searchByKeyword(query, latitude, longitude, limit);
        upsertAll(fetchedRestaurants);
    }

    private void upsertAll(List<RestaurantEntity> fetchedRestaurants) {
        for (RestaurantEntity fetchedRestaurant : fetchedRestaurants) {
            Optional<RestaurantEntity> existing = restaurantRepository.findByProviderAndProviderPlaceId(
                    fetchedRestaurant.getProvider(),
                    fetchedRestaurant.getProviderPlaceId()
            );
            if (existing.isPresent()) {
                RestaurantEntity restaurant = existing.get();
                restaurant.updateFrom(
                        fetchedRestaurant.getName(),
                        fetchedRestaurant.getCategory(),
                        fetchedRestaurant.getAddress(),
                        fetchedRestaurant.getLatitude(),
                        fetchedRestaurant.getLongitude()
                );
                restaurantRepository.save(restaurant);
                continue;
            }
            restaurantRepository.save(fetchedRestaurant);
        }
    }

    private RestaurantResponse toResponse(RestaurantEntity restaurant, Double latitude, Double longitude) {
        Long distanceMeters = null;
        if (latitude != null && longitude != null) {
            distanceMeters = Math.round(haversineMeters(latitude, longitude, restaurant.getLatitude(), restaurant.getLongitude()));
        }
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
