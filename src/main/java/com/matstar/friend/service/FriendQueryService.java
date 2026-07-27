package com.matstar.friend.service;

import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.friend.api.dto.FriendResponse;
import com.matstar.friend.entity.FollowEntity;
import com.matstar.friend.repository.FollowRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class FriendQueryService {

    private final ProfileRepository profileRepository;
    private final FollowRepository followRepository;

    @Transactional(readOnly = true)
    public List<FriendResponse> getFriends(Long profileId) {
        loadProfile(profileId);

        List<FollowEntity> follows = followRepository.findAllByUserIdOrderByCreatedAtDesc(profileId);
        Map<Long, ProfileEntity> profileById = new HashMap<>();
        profileRepository.findAllById(follows.stream().map(FollowEntity::getFriendUserId).toList())
                .forEach(profile -> profileById.put(profile.getId(), profile));

        return follows.stream()
                .map(follow -> profileById.get(follow.getFriendUserId()))
                .filter(profile -> profile != null && profile.isActive())
                .map(profile -> new FriendResponse(profile.getId(), profile.getNickname(), profile.getAvatarUrl()))
                .toList();
    }

    private void loadProfile(Long profileId) {
        profileRepository.findById(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }
}
