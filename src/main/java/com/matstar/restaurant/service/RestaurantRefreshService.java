package com.matstar.restaurant.service;

import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RestaurantRefreshService {

    private final RestaurantRepository restaurantRepository;

    @Transactional
    public void syncFetchedRestaurants(List<RestaurantEntity> fetchedRestaurants) {
        Instant syncedAt = Instant.now();
        for (RestaurantEntity fetchedRestaurant : fetchedRestaurants) {
            fetchedRestaurant.markUpdatedAt(syncedAt);

            restaurantRepository.findByProviderAndProviderPlaceId(
                    fetchedRestaurant.getProvider(),
                    fetchedRestaurant.getProviderPlaceId()
            ).ifPresentOrElse(restaurant -> {
                restaurant.updateFrom(
                        fetchedRestaurant.getName(),
                        fetchedRestaurant.getCategory(),
                        fetchedRestaurant.getAddress(),
                        fetchedRestaurant.getLatitude(),
                        fetchedRestaurant.getLongitude()
                );
                restaurant.markUpdatedAt(syncedAt);
                restaurantRepository.save(restaurant);
            }, () -> restaurantRepository.save(fetchedRestaurant));
        }
    }
}
