package com.matstar.rating.repository;

import com.matstar.rating.entity.RatingEntity;
import com.matstar.report.domain.ReportTargetType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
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
            and not exists (
                select 1
                from ReportEntity report
                where report.reporter.id = :profileId
                  and report.targetType = :userTargetType
                  and report.targetId = rating.profile.id
            )
            and not exists (
                select 1
                from ReportEntity report
                where report.reporter.id = :profileId
                  and report.targetType = :ratingTargetType
                  and report.targetId = rating.id
            )
            order by rating.visitedAt desc, rating.id desc
            """)
    List<RatingEntity> findVisibleByRestaurantIdOrderByVisitedAtDescIdDesc(
            @Param("profileId") Long profileId,
            @Param("restaurantId") Long restaurantId,
            @Param("acceptedStatus") String acceptedStatus,
            @Param("userTargetType") ReportTargetType userTargetType,
            @Param("ratingTargetType") ReportTargetType ratingTargetType
    );

    @Query("""
            select
                rating.restaurant.id as restaurantId,
                rating.restaurant.name as name,
                rating.restaurant.category as category,
                rating.restaurant.latitude as latitude,
                rating.restaurant.longitude as longitude,
                count(rating.id) as visibleRatingCount,
                sum(case when rating.profile.id = :profileId then 1 else 0 end) as myRatingCount,
                avg(rating.score) as averageScore
            from RatingEntity rating
            where rating.restaurant.latitude between :southLatitude and :northLatitude
              and rating.restaurant.longitude between :westLongitude and :eastLongitude
              and rating.score >= :minScore
              and (:cursor is null or rating.restaurant.id > :cursor)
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
              and not exists (
                    select 1
                    from ReportEntity report
                    where report.reporter.id = :profileId
                      and report.targetType = :userTargetType
                      and report.targetId = rating.profile.id
              )
              and not exists (
                    select 1
                    from ReportEntity report
                    where report.reporter.id = :profileId
                      and report.targetType = :ratingTargetType
                      and report.targetId = rating.id
              )
              and (
                    :scope = 'ALL'
                    or (:scope = 'MINE' and rating.profile.id = :profileId)
                    or (:scope = 'FRIENDS' and rating.profile.id <> :profileId)
              )
            group by
                rating.restaurant.id,
                rating.restaurant.name,
                rating.restaurant.category,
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
            @Param("minScore") BigDecimal minScore,
            @Param("cursor") Long cursor,
            @Param("scope") String scope,
            @Param("acceptedStatus") String acceptedStatus,
            @Param("userTargetType") ReportTargetType userTargetType,
            @Param("ratingTargetType") ReportTargetType ratingTargetType,
            Pageable pageable
    );
}
