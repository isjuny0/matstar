package com.matstar.rating.repository;

import com.matstar.rating.entity.RatingEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface RatingRepository extends JpaRepository<RatingEntity, Long> {

    boolean existsByProfileIdAndRestaurantId(Long profileId, Long restaurantId);

    @Query("""
            select distinct rating
            from RatingEntity rating
            join fetch rating.profile
            join fetch rating.restaurant
            where rating.profile.id = :profileId
            order by rating.visitedAt desc, rating.id desc
            """)
    List<RatingEntity> findAllByProfileIdOrderByVisitedAtDescIdDesc(@Param("profileId") Long profileId);

    @Query("""
            select distinct rating
            from RatingEntity rating
            join fetch rating.profile
            join fetch rating.restaurant
            where rating.restaurant.id = :restaurantId
            and (
                rating.profile.id = :profileId
                or exists (
                    select 1
                    from FollowEntity follow
                    where follow.userId = :profileId
                      and follow.friendUserId = rating.profile.id
                      and follow.status = :acceptedStatus
                )
            )
            order by rating.visitedAt desc, rating.id desc
            """)
    List<RatingEntity> findVisibleByRestaurantIdOrderByVisitedAtDescIdDesc(
            @Param("profileId") Long profileId,
            @Param("restaurantId") Long restaurantId,
            @Param("acceptedStatus") String acceptedStatus
    );
}
