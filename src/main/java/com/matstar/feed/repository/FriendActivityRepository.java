package com.matstar.feed.repository;

import com.matstar.auth.profile.entity.ProfileStatus;
import com.matstar.feed.entity.FriendActivityEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface FriendActivityRepository extends JpaRepository<FriendActivityEntity, Long> {

    @Query("""
            select activity
            from FriendActivityEntity activity
            join fetch activity.actorProfile
            left join fetch activity.rating rating
            left join fetch rating.restaurant
            where activity.actorProfile.status = :activeStatus
              and exists (
                select 1
                from FollowEntity follow
                where follow.userId = :profileId
                  and follow.friendUserId = activity.actorProfile.id
              )
              and not exists (
                select 1
                from BlockEntity block
                where (block.blockerId = :profileId and block.blockedId = activity.actorProfile.id)
                   or (block.blockerId = activity.actorProfile.id and block.blockedId = :profileId)
              )
              and (:cursor is null or activity.id < :cursor)
            order by activity.id desc
            """)
    List<FriendActivityEntity> findVisibleByProfileIdBeforeCursorOrderByIdDesc(
            @Param("profileId") Long profileId,
            @Param("cursor") Long cursor,
            @Param("activeStatus") ProfileStatus activeStatus,
            Pageable pageable
    );
}
