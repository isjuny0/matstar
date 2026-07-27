package com.matstar.friend.service;

import com.matstar.auth.profile.entity.ProfileEntity;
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
        lockProfilePair(profileId, friendProfileId);
        followRepository.deleteByUserIdAndFriendUserId(profileId, friendProfileId);
        followRepository.deleteByUserIdAndFriendUserId(friendProfileId, profileId);
    }

    private ProfileEntity loadProfileForUpdate(Long profileId) {
        return profileRepository.findByIdForUpdate(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

    private void lockProfilePair(Long firstProfileId, Long secondProfileId) {
        Long lowerProfileId = Math.min(firstProfileId, secondProfileId);
        Long higherProfileId = Math.max(firstProfileId, secondProfileId);
        loadProfileForUpdate(lowerProfileId);
        if (!lowerProfileId.equals(higherProfileId)) {
            loadProfileForUpdate(higherProfileId);
        }
    }
}
