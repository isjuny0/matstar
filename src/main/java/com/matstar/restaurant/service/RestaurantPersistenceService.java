package com.matstar.restaurant.service;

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

    @Transactional
    public RestaurantResponse resolve(RestaurantResolveRequest request) {
        Instant syncedAt = Instant.now();
        RestaurantEntity savedRestaurant = restaurantRepository.findByProviderAndProviderPlaceId(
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
            return restaurantRepository.save(restaurant);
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
}
