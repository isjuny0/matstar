package com.matstar.friend.service;

import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.friend.repository.FollowRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FriendRelationService {

    private final ProfileRepository profileRepository;
    private final FollowRepository followRepository;

    @Transactional
    public void deleteFriendRelation(Long profileId, Long friendProfileId) {
        loadProfile(profileId);
        followRepository.deleteByUserIdAndFriendUserId(profileId, friendProfileId);
        followRepository.deleteByUserIdAndFriendUserId(friendProfileId, profileId);
    }

    private void loadProfile(Long profileId) {
        profileRepository.findById(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }
}
