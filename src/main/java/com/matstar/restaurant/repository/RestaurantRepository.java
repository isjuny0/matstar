package com.matstar.restaurant.repository;

import com.matstar.restaurant.entity.RestaurantEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RestaurantRepository extends JpaRepository<RestaurantEntity, Long> {

    Optional<RestaurantEntity> findByProviderAndProviderPlaceId(String provider, String providerPlaceId);

    List<RestaurantEntity> findAllByLatitudeBetweenAndLongitudeBetween(
            Double minimumLatitude,
            Double maximumLatitude,
            Double minimumLongitude,
            Double maximumLongitude
    );

    List<RestaurantEntity> findByNameContainingIgnoreCase(String name, Pageable pageable);
}
