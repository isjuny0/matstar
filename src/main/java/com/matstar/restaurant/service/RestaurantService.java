package com.matstar.restaurant.service;

import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.restaurant.api.dto.RestaurantPreviewResponse;
import com.matstar.restaurant.api.dto.RestaurantResolveRequest;
import com.matstar.restaurant.api.dto.RestaurantResponse;
import com.matstar.restaurant.entity.RestaurantEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RestaurantService {

    private final KakaoLocalRestaurantClient kakaoLocalRestaurantClient;
    private final RestaurantSearchCacheService restaurantSearchCacheService;
    private final RestaurantPersistenceService restaurantPersistenceService;

    public List<RestaurantPreviewResponse> findNearby(double latitude, double longitude, int radiusMeters, int limit) {
        validatePositive(radiusMeters);
        validatePositive(limit);
        return toPreviewResponses(
                restaurantSearchCacheService.findNearby(
                        latitude,
                        longitude,
                        radiusMeters,
                        limit,
                        () -> kakaoLocalRestaurantClient.searchNearby(latitude, longitude, radiusMeters, limit)
                ),
                latitude,
                longitude
        );
    }

    public List<RestaurantPreviewResponse> search(String query, Double latitude, Double longitude, int limit) {
        validateSearchQuery(query);
        validateSearchCoordinates(latitude, longitude);
        validatePositive(limit);
        return toPreviewResponses(
                restaurantSearchCacheService.search(
                        query,
                        latitude,
                        longitude,
                        limit,
                        () -> kakaoLocalRestaurantClient.searchByKeyword(query, latitude, longitude, limit)
                ),
                latitude,
                longitude
        );
    }

    public RestaurantResponse resolve(RestaurantResolveRequest request) {
        return restaurantPersistenceService.resolve(request);
    }

    private List<RestaurantPreviewResponse> toPreviewResponses(List<RestaurantEntity> restaurants, Double latitude, Double longitude) {
        return restaurants.stream()
                .map(restaurant -> new RestaurantPreviewResponse(
                        restaurant.getProvider(),
                        restaurant.getProviderPlaceId(),
                        restaurant.getName(),
                        restaurant.getCategory(),
                        restaurant.getAddress(),
                        restaurant.getCadastralAddress(),
                        restaurant.getLatitude(),
                        restaurant.getLongitude(),
                        distanceMeters(latitude, longitude, restaurant)
                ))
                .sorted(Comparator.comparing(RestaurantPreviewResponse::distanceMeters, Comparator.nullsLast(Long::compareTo)))
                .toList();
    }

    private Long distanceMeters(Double latitude, Double longitude, RestaurantEntity restaurant) {
        if (latitude == null || longitude == null) {
            return null;
        }
        double earthRadiusMeters = 6_371_000.0;
        double deltaLatitude = Math.toRadians(restaurant.getLatitude() - latitude);
        double deltaLongitude = Math.toRadians(restaurant.getLongitude() - longitude);
        double a = Math.pow(Math.sin(deltaLatitude / 2), 2)
                + Math.cos(Math.toRadians(latitude))
                * Math.cos(Math.toRadians(restaurant.getLatitude()))
                * Math.pow(Math.sin(deltaLongitude / 2), 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return Math.round(earthRadiusMeters * c);
    }

    private void validateSearchQuery(String query) {
        if (!StringUtils.hasText(query)) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }

    private void validateSearchCoordinates(Double latitude, Double longitude) {
        if ((latitude == null) != (longitude == null)) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }

    private void validatePositive(int value) {
        if (value < 1) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }
}
