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
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class RestaurantService {

    private final KakaoLocalRestaurantClient kakaoLocalRestaurantClient;
    private final RestaurantPersistenceService restaurantPersistenceService;

    public List<RestaurantPreviewResponse> findNearby(double latitude, double longitude, int radiusMeters, int limit) {
        validatePositive(radiusMeters);
        validatePositive(limit);
        return toPreviewResponses(
                kakaoLocalRestaurantClient.searchNearby(latitude, longitude, radiusMeters, limit),
                latitude,
                longitude
        );
    }

    public List<RestaurantPreviewResponse> search(String query, Double latitude, Double longitude, int limit) {
        String normalizedQuery = validateAndNormalizeSearchQuery(query);
        validateSearchCoordinates(latitude, longitude);
        validatePositive(limit);
        return toPreviewResponses(
                kakaoLocalRestaurantClient.searchByKeyword(query, latitude, longitude, limit).stream()
                        .filter(restaurant -> matchesSearchQuery(restaurant, normalizedQuery))
                        .toList(),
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

    private boolean matchesSearchQuery(RestaurantEntity restaurant, String normalizedQuery) {
        return normalizeForSearch(restaurant.getName()).contains(normalizedQuery)
                || normalizeForSearch(restaurant.getCategory()).contains(normalizedQuery);
    }

    private String normalizeForSearch(String value) {
        if (value == null) {
            return "";
        }
        return value.codePoints()
                .filter(codePoint -> !Character.isWhitespace(codePoint) && !Character.isSpaceChar(codePoint))
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
                .toString()
                .toLowerCase(Locale.ROOT);
    }

    private String validateAndNormalizeSearchQuery(String query) {
        if (!StringUtils.hasText(query)) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
        String normalizedQuery = normalizeForSearch(query);
        if (normalizedQuery.isEmpty()) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
        return normalizedQuery;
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
