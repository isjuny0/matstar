package com.matstar.friend.repository;

import com.matstar.friend.entity.FollowEntity;
import com.matstar.friend.entity.FollowId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FollowRepository extends JpaRepository<FollowEntity, FollowId> {

    boolean existsByUserIdAndFriendUserId(Long userId, Long friendUserId);

    Optional<FollowEntity> findByUserIdAndFriendUserId(Long userId, Long friendUserId);

    void deleteByUserIdAndFriendUserId(Long userId, Long friendUserId);

    void deleteByUserIdOrFriendUserId(Long userId, Long friendUserId);

    List<FollowEntity> findAllByUserIdAndStatus(Long userId, String status);

    List<FollowEntity> findAllByUserIdAndStatusOrderByAcceptedAtDesc(Long userId, String status);
}
