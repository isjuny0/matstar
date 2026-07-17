package com.matstar.restaurant.service;

import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RestaurantRefreshService {

    private final RestaurantRepository restaurantRepository;

    @Transactional
    public List<RestaurantEntity> syncFetchedRestaurants(List<RestaurantEntity> fetchedRestaurants) {
        Instant syncedAt = Instant.now();
        List<RestaurantEntity> savedRestaurants = new ArrayList<>(fetchedRestaurants.size());
        for (RestaurantEntity fetchedRestaurant : fetchedRestaurants) {
            fetchedRestaurant.markUpdatedAt(syncedAt);

            RestaurantEntity savedRestaurant = restaurantRepository.findByProviderAndProviderPlaceId(
                    fetchedRestaurant.getProvider(),
                    fetchedRestaurant.getProviderPlaceId()
            ).map(restaurant -> {
                restaurant.updateFrom(
                        fetchedRestaurant.getName(),
                        fetchedRestaurant.getCategory(),
                        fetchedRestaurant.getAddress(),
                        fetchedRestaurant.getCadastralAddress(),
                        fetchedRestaurant.getLatitude(),
                        fetchedRestaurant.getLongitude()
                );
                restaurant.markUpdatedAt(syncedAt);
                return restaurantRepository.save(restaurant);
            }).orElseGet(() -> restaurantRepository.save(fetchedRestaurant));
            savedRestaurants.add(savedRestaurant);
        }
        return savedRestaurants;
    }
}
