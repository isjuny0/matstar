package com.matstar.restaurant.service;

import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.restaurant.api.dto.RestaurantResponse;
import com.matstar.restaurant.api.dto.RestaurantResolveRequest;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class RestaurantPersistenceService {

    private final RestaurantRepository restaurantRepository;
    private final KakaoLocalRestaurantClient kakaoLocalRestaurantClient;

    @Transactional
    public RestaurantResponse resolve(RestaurantResolveRequest request) {
        validateProvider(request.provider());
        RestaurantEntity validatedRestaurant = loadValidatedRestaurant(request);
        Instant syncedAt = Instant.now();
        RestaurantEntity savedRestaurant = restaurantRepository.findByProviderAndProviderPlaceId(
                validatedRestaurant.getProvider(),
                validatedRestaurant.getProviderPlaceId()
        ).map(restaurant -> {
            restaurant.updateFrom(
                    validatedRestaurant.getName(),
                    validatedRestaurant.getCategory(),
                    validatedRestaurant.getAddress(),
                    validatedRestaurant.getCadastralAddress(),
                    validatedRestaurant.getLatitude(),
                    validatedRestaurant.getLongitude()
            );
            restaurant.markUpdatedAt(syncedAt);
            return restaurantRepository.save(restaurant);
        }).orElseGet(() -> {
            RestaurantEntity restaurant = new RestaurantEntity(
                    validatedRestaurant.getProvider(),
                    validatedRestaurant.getProviderPlaceId(),
                    validatedRestaurant.getName(),
                    validatedRestaurant.getCategory(),
                    validatedRestaurant.getAddress(),
                    validatedRestaurant.getCadastralAddress(),
                    validatedRestaurant.getLatitude(),
                    validatedRestaurant.getLongitude()
            );
            restaurant.markUpdatedAt(syncedAt);
            return restaurantRepository.save(restaurant);
        });

        return new RestaurantResponse(
                savedRestaurant.getId(),
                savedRestaurant.getProvider(),
                savedRestaurant.getName(),
                savedRestaurant.getCategory(),
                savedRestaurant.getAddress(),
                savedRestaurant.getLatitude(),
                savedRestaurant.getLongitude(),
                null
        );
    }

    private RestaurantEntity loadValidatedRestaurant(RestaurantResolveRequest request) {
        return kakaoLocalRestaurantClient.searchByKeyword(request.name(), request.latitude(), request.longitude(), 15).stream()
                .filter(restaurant -> request.providerPlaceId().equals(restaurant.getProviderPlaceId()))
                .findFirst()
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

    private void validateProvider(String provider) {
        if (provider == null || !"KAKAO".equalsIgnoreCase(provider.trim())) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }
}
