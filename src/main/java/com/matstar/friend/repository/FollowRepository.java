package com.matstar.friend.repository;

import com.matstar.friend.entity.FollowEntity;
import com.matstar.friend.entity.FollowId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface FollowRepository extends JpaRepository<FollowEntity, FollowId> {

    boolean existsByUserIdAndFriendUserId(Long userId, Long friendUserId);

    Optional<FollowEntity> findByUserIdAndFriendUserId(Long userId, Long friendUserId);

    void deleteByUserIdAndFriendUserId(Long userId, Long friendUserId);

    @Modifying
    @Query("""
            delete from FollowEntity follow
            where follow.userId = :profileId
               or follow.friendUserId = :profileId
            """)
    void deleteByProfileIdInEitherDirection(Long profileId);

    List<FollowEntity> findAllByUserIdOrderByAcceptedAtDesc(Long userId);
}
