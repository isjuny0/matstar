package com.matstar.restaurant.service;

import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.restaurant.api.dto.RestaurantResponse;
import com.matstar.restaurant.entity.RestaurantEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
public class RestaurantService {

    private final KakaoLocalRestaurantClient kakaoLocalRestaurantClient;
    private final RestaurantRefreshService restaurantRefreshService;

    public RestaurantService(
            KakaoLocalRestaurantClient kakaoLocalRestaurantClient,
            RestaurantRefreshService restaurantRefreshService
    ) {
        this.kakaoLocalRestaurantClient = kakaoLocalRestaurantClient;
        this.restaurantRefreshService = restaurantRefreshService;
    }

    public List<RestaurantResponse> findNearby(double latitude, double longitude, int radiusMeters, int limit) {
        validatePositive(radiusMeters);
        validatePositive(limit);
        List<RestaurantEntity> remoteResults = kakaoLocalRestaurantClient.searchNearby(latitude, longitude, radiusMeters, limit);
        restaurantRefreshService.syncFetchedRestaurants(remoteResults);
        return toResponses(remoteResults, latitude, longitude);
    }

    public List<RestaurantResponse> search(String query, Double latitude, Double longitude, int limit) {
        validateSearchQuery(query);
        validatePositive(limit);
        List<RestaurantEntity> remoteResults = kakaoLocalRestaurantClient.searchByKeyword(query, latitude, longitude, limit);
        restaurantRefreshService.syncFetchedRestaurants(remoteResults);
        return toResponses(remoteResults, latitude, longitude);
    }

    private List<RestaurantResponse> toResponses(List<RestaurantEntity> restaurants, Double latitude, Double longitude) {
        return restaurants.stream()
                .map(restaurant -> new RestaurantResponse(
                        restaurant.getId(),
                        restaurant.getProvider(),
                        restaurant.getName(),
                        restaurant.getCategory(),
                        restaurant.getAddress(),
                        restaurant.getLatitude(),
                        restaurant.getLongitude(),
                        distanceMeters(latitude, longitude, restaurant)
                ))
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

    private void validatePositive(int value) {
        if (value < 1) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }
}
