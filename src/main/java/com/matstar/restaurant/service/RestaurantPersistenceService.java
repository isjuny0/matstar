package com.matstar.restaurant.service;

import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.restaurant.api.dto.RestaurantResponse;
import com.matstar.restaurant.api.dto.RestaurantResolveRequest;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class RestaurantPersistenceService {

    private final RestaurantRepository restaurantRepository;

    public RestaurantResponse resolve(RestaurantResolveRequest request) {
        validateProvider(request.provider());
        Instant syncedAt = Instant.now();
        RestaurantEntity savedRestaurant = saveRestaurant(request, syncedAt);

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

    private RestaurantEntity saveRestaurant(RestaurantResolveRequest request, Instant syncedAt) {
        try {
            return restaurantRepository.findByProviderAndProviderPlaceId(
                    request.provider(),
                    request.providerPlaceId()
            ).map(restaurant -> {
                restaurant.updateFrom(
                        request.name(),
                        request.category(),
                        request.address(),
                        request.cadastralAddress(),
                        request.latitude(),
                        request.longitude()
                );
                restaurant.markUpdatedAt(syncedAt);
                return restaurantRepository.saveAndFlush(restaurant);
            }).orElseGet(() -> {
                RestaurantEntity restaurant = new RestaurantEntity(
                        request.provider(),
                        request.providerPlaceId(),
                        request.name(),
                        request.category(),
                        request.address(),
                        request.cadastralAddress(),
                        request.latitude(),
                        request.longitude()
                );
                restaurant.markUpdatedAt(syncedAt);
                return restaurantRepository.saveAndFlush(restaurant);
            });
        } catch (DataIntegrityViolationException ex) {
            return restaurantRepository.findByProviderAndProviderPlaceId(
                    request.provider(),
                    request.providerPlaceId()
            ).orElseThrow(() -> ex);
        }
    }

    private void validateProvider(String provider) {
        if (provider == null || !"KAKAO".equalsIgnoreCase(provider.trim())) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }
}
