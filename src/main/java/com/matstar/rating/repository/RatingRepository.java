package com.matstar.rating.repository;

import com.matstar.rating.entity.RatingEntity;
import com.matstar.auth.profile.entity.ProfileStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface RatingRepository extends JpaRepository<RatingEntity, Long> {

    boolean existsByProfileIdAndRestaurantId(Long profileId, Long restaurantId);

    long deleteByProfileId(Long profileId);

    @Query("select rating.id from RatingEntity rating where rating.profile.id = :profileId")
    List<Long> findIdsByProfileId(@Param("profileId") Long profileId);

    @Query("""
            select rating
            from RatingEntity rating
            join fetch rating.restaurant
            where rating.profile.id = :profileId
            order by rating.visitedAt desc, rating.id desc
            """)
    List<RatingEntity> findMyRatingsOrderByVisitedAtDescIdDesc(
            @Param("profileId") Long profileId,
            Pageable pageable
    );

    @Query("""
            select rating
            from RatingEntity rating
            join fetch rating.restaurant
            where rating.profile.id = :profileId
              and (
                    rating.visitedAt < :cursorVisitedAt
                    or (rating.visitedAt = :cursorVisitedAt and rating.id < :cursorRatingId)
              )
            order by rating.visitedAt desc, rating.id desc
            """)
    List<RatingEntity> findMyRatingsBeforeCursorOrderByVisitedAtDescIdDesc(
            @Param("profileId") Long profileId,
            @Param("cursorVisitedAt") Instant cursorVisitedAt,
            @Param("cursorRatingId") Long cursorRatingId,
            Pageable pageable
    );

    @Query("""
            select count(rating) as totalCount, avg(rating.score) as averageScore
            from RatingEntity rating
            where rating.profile.id = :profileId
            """)
    MyRatingSummaryView getMyRatingSummary(@Param("profileId") Long profileId);

    @Query("""
            select distinct rating
            from RatingEntity rating
            join fetch rating.profile
            join fetch rating.restaurant
            where rating.profile.id = :profileId
              and rating.restaurant.id = :restaurantId
            order by rating.visitedAt desc, rating.id desc
            """)
    Optional<RatingEntity> findMyByRestaurantIdAndProfileId(
            @Param("profileId") Long profileId,
            @Param("restaurantId") Long restaurantId
    );

    @Query("""
            select distinct rating
            from RatingEntity rating
            join fetch rating.profile
            join fetch rating.restaurant
            where rating.restaurant.id = :restaurantId
            and rating.profile.id <> :profileId
            and rating.profile.status = :activeStatus
            and exists (
                select 1
                from FollowEntity follow
                where follow.userId = :profileId
                  and follow.friendUserId = rating.profile.id
            )
            and not exists (
                select 1
                from BlockEntity block
                where (block.blockerId = :profileId and block.blockedId = rating.profile.id)
                   or (block.blockerId = rating.profile.id and block.blockedId = :profileId)
            )
            order by rating.visitedAt desc, rating.id desc
            """)
    List<RatingEntity> findVisibleFriendRatingsByRestaurantIdOrderByVisitedAtDescIdDesc(
            @Param("profileId") Long profileId,
            @Param("restaurantId") Long restaurantId,
            @Param("activeStatus") ProfileStatus activeStatus
    );

    @Query("""
            select rating
            from RatingEntity rating
            join fetch rating.profile
            join fetch rating.restaurant
            where rating.profile.status = :activeStatus
              and exists (
                select 1
                from FollowEntity follow
                where follow.userId = :profileId
                  and follow.friendUserId = rating.profile.id
              )
              and not exists (
                select 1
                from BlockEntity block
                where (block.blockerId = :profileId and block.blockedId = rating.profile.id)
                   or (block.blockerId = rating.profile.id and block.blockedId = :profileId)
              )
              and (:cursor is null or rating.id < :cursor)
            order by rating.id desc
            """)
    List<RatingEntity> findVisibleFriendRatingsBeforeCursorOrderByIdDesc(
            @Param("profileId") Long profileId,
            @Param("cursor") Long cursor,
            @Param("activeStatus") ProfileStatus activeStatus,
            Pageable pageable
    );

    @Query("""
            select rating
            from RatingEntity rating
            join fetch rating.profile
            join fetch rating.restaurant
            where rating.profile.status = :activeStatus
              and (
                    rating.profile.id = :profileId
                    or (
                        exists (
                            select 1
                            from FollowEntity follow
                            where follow.userId = :profileId
                              and follow.friendUserId = rating.profile.id
                        )
                        and not exists (
                            select 1
                            from BlockEntity block
                            where (block.blockerId = :profileId and block.blockedId = rating.profile.id)
                               or (block.blockerId = rating.profile.id and block.blockedId = :profileId)
                        )
                    )
              )
            order by rating.createdAt desc, rating.id desc
            """)
    List<RatingEntity> findVisibleFeedRatingsOrderByCreatedAtDescIdDesc(
            @Param("profileId") Long profileId,
            @Param("activeStatus") ProfileStatus activeStatus,
            Pageable pageable
    );

    @Query("""
            select rating
            from RatingEntity rating
            join fetch rating.profile
            join fetch rating.restaurant
            where rating.profile.status = :activeStatus
              and (
                    rating.profile.id = :profileId
                    or (
                        exists (
                            select 1
                            from FollowEntity follow
                            where follow.userId = :profileId
                              and follow.friendUserId = rating.profile.id
                        )
                        and not exists (
                            select 1
                            from BlockEntity block
                            where (block.blockerId = :profileId and block.blockedId = rating.profile.id)
                               or (block.blockerId = rating.profile.id and block.blockedId = :profileId)
                        )
                    )
              )
              and (
                    rating.createdAt < :cursorCreatedAt
                    or (rating.createdAt = :cursorCreatedAt and rating.id < :cursorRatingId)
              )
            order by rating.createdAt desc, rating.id desc
            """)
    List<RatingEntity> findVisibleFeedRatingsBeforeCursorOrderByCreatedAtDescIdDesc(
            @Param("profileId") Long profileId,
            @Param("activeStatus") ProfileStatus activeStatus,
            @Param("cursorCreatedAt") Instant cursorCreatedAt,
            @Param("cursorRatingId") Long cursorRatingId,
            Pageable pageable
    );

    @Query("""
            select
                rating.restaurant.id as restaurantId,
                rating.restaurant.name as name,
                rating.restaurant.category as category,
                rating.restaurant.address as address,
                rating.restaurant.cadastralAddress as cadastralAddress,
                rating.restaurant.latitude as latitude,
                rating.restaurant.longitude as longitude,
                avg(rating.score) as averageScore
            from RatingEntity rating
              where rating.restaurant.latitude between :southLatitude and :northLatitude
              and rating.restaurant.longitude between :westLongitude and :eastLongitude
              and (:cursor is null or rating.restaurant.id > :cursor)
              and (:categoryKey is null or rating.restaurant.categoryKey = :categoryKey)
              and (
                    rating.profile.id = :profileId
                    or exists (
                        select 1
                        from FollowEntity follow
                        where follow.userId = :profileId
                          and follow.friendUserId = rating.profile.id
                    )
              )
              and rating.profile.status = :activeStatus
              and not exists (
                    select 1
                    from BlockEntity block
                    where (block.blockerId = :profileId and block.blockedId = rating.profile.id)
                       or (block.blockerId = rating.profile.id and block.blockedId = :profileId)
              )
            group by
                rating.restaurant.id,
                rating.restaurant.name,
                rating.restaurant.category,
                rating.restaurant.address,
                rating.restaurant.cadastralAddress,
                rating.restaurant.latitude,
                rating.restaurant.longitude
            order by rating.restaurant.id asc
            """)
    List<MapRatingPinView> findVisibleRatingPinsByViewport(
            @Param("profileId") Long profileId,
            @Param("southLatitude") double southLatitude,
            @Param("northLatitude") double northLatitude,
            @Param("westLongitude") double westLongitude,
            @Param("eastLongitude") double eastLongitude,
            @Param("cursor") Long cursor,
            @Param("categoryKey") String categoryKey,
            @Param("activeStatus") ProfileStatus activeStatus,
            Pageable pageable
    );
}
