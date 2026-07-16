package com.matstar.friend.service;

import com.matstar.auth.entity.ProfileEntity;
import com.matstar.auth.repository.ProfileRepository;
import com.matstar.friend.entity.BlockEntity;
import com.matstar.friend.repository.BlockRepository;
import com.matstar.friend.repository.FollowRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BlockService {

    private final ProfileRepository profileRepository;
    private final FollowRepository followRepository;
    private final BlockRepository blockRepository;

    @Transactional
    public void blockUser(Long blockerId, Long blockedId) {
        validateProfileIds(blockerId, blockedId);
        lockProfilePair(blockerId, blockedId);
        loadProfile(blockerId);
        loadProfile(blockedId);

        followRepository.deleteByUserIdAndFriendUserId(blockerId, blockedId);
        followRepository.deleteByUserIdAndFriendUserId(blockedId, blockerId);

        if (blockRepository.existsByBlockerIdAndBlockedId(blockerId, blockedId)) {
            return;
        }

        try {
            blockRepository.save(new BlockEntity(blockerId, blockedId));
        } catch (DataIntegrityViolationException ex) {
            if (!blockRepository.existsByBlockerIdAndBlockedId(blockerId, blockedId)) {
                throw new ApiException(GlobalErrorCode.CONFLICT);
            }
        }
    }

    @Transactional
    public void unblockUser(Long blockerId, Long blockedId) {
        validateProfileIds(blockerId, blockedId);
        lockProfilePair(blockerId, blockedId);
        loadProfile(blockerId);
        loadProfile(blockedId);
        blockRepository.deleteByBlockerIdAndBlockedId(blockerId, blockedId);
    }

    private void validateProfileIds(Long blockerId, Long blockedId) {
        if (blockerId == null || blockedId == null) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
        if (blockerId.equals(blockedId)) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }

    private ProfileEntity loadProfile(Long profileId) {
        return profileRepository.findById(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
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
