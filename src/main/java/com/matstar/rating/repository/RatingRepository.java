package com.matstar.rating.repository;

import com.matstar.rating.entity.RatingEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RatingRepository extends JpaRepository<RatingEntity, Long> {

    boolean existsByProfileIdAndRestaurantId(Long profileId, Long restaurantId);
}
