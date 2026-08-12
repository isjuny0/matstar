package com.matstar.restaurant.repository;

import com.matstar.restaurant.entity.RestaurantSaveEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface RestaurantSaveRepository extends JpaRepository<RestaurantSaveEntity, Long> {

    boolean existsByProfileIdAndRestaurantId(Long profileId, Long restaurantId);

    void deleteByProfileIdAndRestaurantId(Long profileId, Long restaurantId);

    @Query("""
            select restaurantSave
            from RestaurantSaveEntity restaurantSave
            join fetch restaurantSave.restaurant
            where restaurantSave.profile.id = :profileId
              and (:cursor is null or restaurantSave.id < :cursor)
            order by restaurantSave.id desc
            """)
    List<RestaurantSaveEntity> findByProfileIdBeforeCursorOrderByIdDesc(
            @Param("profileId") Long profileId,
            @Param("cursor") Long cursor,
            Pageable pageable
    );
}
