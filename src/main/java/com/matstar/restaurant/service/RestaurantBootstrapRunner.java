package com.matstar.restaurant.service;

import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "matstar.restaurant.bootstrap", name = "enabled", havingValue = "true")
public class RestaurantBootstrapRunner implements ApplicationRunner {

    private static final int SEARCH_RADIUS_METERS = 2_000;
    private static final int SEARCH_LIMIT = 15;
    private static final List<SeedPoint> SEED_POINTS = List.of(
            new SeedPoint(35.1340317, 129.0999605)
    );

    private final RestaurantRepository restaurantRepository;
    private final KakaoLocalRestaurantClient kakaoLocalRestaurantClient;
    private final RestaurantRefreshService restaurantRefreshService;

    @Override
    public void run(ApplicationArguments args) {
        if (restaurantRepository.count() > 0) {
            return;
        }

        for (SeedPoint seedPoint : SEED_POINTS) {
            List<RestaurantEntity> fetchedRestaurants = kakaoLocalRestaurantClient.searchNearby(
                    seedPoint.latitude(),
                    seedPoint.longitude(),
                    SEARCH_RADIUS_METERS,
                    SEARCH_LIMIT
            );
            restaurantRefreshService.syncFetchedRestaurants(fetchedRestaurants);
        }
    }

    private record SeedPoint(double latitude, double longitude) {
    }
}
