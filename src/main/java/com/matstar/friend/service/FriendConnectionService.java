package com.matstar.friend.service;

import com.matstar.auth.entity.ProfileEntity;
import com.matstar.auth.repository.ProfileRepository;
import com.matstar.friend.api.dto.FriendResponse;
import com.matstar.friend.api.dto.InviteLinkResponse;
import com.matstar.friend.repository.BlockRepository;
import com.matstar.friend.entity.FollowEntity;
import com.matstar.friend.entity.InviteLinkEntity;
import com.matstar.friend.repository.FollowRepository;
import com.matstar.friend.repository.InviteLinkRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class FriendConnectionService {

    private static final Duration INVITE_LINK_TTL = Duration.ofHours(72);
    private static final int INVITE_LINK_MAX_USES = 10;
    private static final int INVITE_TOKEN_RETRY_LIMIT = 10;

    private final ProfileRepository profileRepository;
    private final InviteLinkRepository inviteLinkRepository;
    private final FollowRepository followRepository;
    private final BlockRepository blockRepository;

    @Transactional
    public InviteLinkResponse createInviteLink(Long inviterProfileId) {
        loadProfile(inviterProfileId);

        Instant now = Instant.now();
        InviteLinkEntity inviteLink = new InviteLinkEntity(
                inviterProfileId,
                generateUniqueToken(),
                now.plus(INVITE_LINK_TTL),
                INVITE_LINK_MAX_USES
        );
        InviteLinkEntity savedInviteLink = inviteLinkRepository.save(inviteLink);
        return new InviteLinkResponse(
                savedInviteLink.getToken(),
                savedInviteLink.getExpiresAt(),
                savedInviteLink.getMaxUses(),
                savedInviteLink.getUseCount()
        );
    }

    @Transactional
    public void acceptInviteLink(Long accepterProfileId, String token) {
        ProfileEntity accepterProfile = loadProfile(accepterProfileId);
        InviteLinkEntity inviteLink = inviteLinkRepository.findByTokenForUpdate(token)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));

        Long inviterProfileId = inviteLink.getInviterId();
        if (inviterProfileId.equals(accepterProfile.getId())) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }

        lockFriendPair(inviterProfileId, accepterProfile.getId());

        if (blockRepository.existsBetween(inviterProfileId, accepterProfile.getId())) {
            throw new ApiException(GlobalErrorCode.FORBIDDEN);
        }

        if (isAlreadyConnected(inviterProfileId, accepterProfileId)) {
            return;
        }

        Instant now = Instant.now();
        if (inviteLink.isRevoked()) {
            throw new ApiException(GlobalErrorCode.INVITE_LINK_REVOKED);
        }
        if (inviteLink.isExpired(now)) {
            throw new ApiException(GlobalErrorCode.INVITE_LINK_EXPIRED);
        }
        if (inviteLink.isExhausted()) {
            throw new ApiException(GlobalErrorCode.INVITE_LINK_EXHAUSTED);
        }

        try {
            followRepository.save(new FollowEntity(inviterProfileId, accepterProfileId, now));
            followRepository.save(new FollowEntity(accepterProfileId, inviterProfileId, now));
            inviteLink.incrementUseCount();
        } catch (DataIntegrityViolationException ex) {
            if (isAlreadyConnected(inviterProfileId, accepterProfileId)) {
                return;
            }
            throw new ApiException(GlobalErrorCode.CONFLICT);
        }
    }

    @Transactional
    public void revokeInviteLink(Long inviterProfileId, String token) {
        loadProfile(inviterProfileId);
        InviteLinkEntity inviteLink = inviteLinkRepository.findByTokenForUpdate(token)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));

        if (!inviteLink.getInviterId().equals(inviterProfileId)) {
            throw new ApiException(GlobalErrorCode.FORBIDDEN);
        }

        inviteLink.revoke(Instant.now());
    }

    @Transactional
    public void deleteFriendRelation(Long profileId, Long friendProfileId) {
        loadProfile(profileId);
        followRepository.deleteByUserIdAndFriendUserId(profileId, friendProfileId);
        followRepository.deleteByUserIdAndFriendUserId(friendProfileId, profileId);
    }

    @Transactional(readOnly = true)
    public List<FriendResponse> getFriends(Long profileId) {
        loadProfile(profileId);

        List<FollowEntity> follows = followRepository.findAllByUserIdAndStatusOrderByAcceptedAtDesc(
                profileId,
                FollowEntity.ACCEPTED
        );
        Map<Long, ProfileEntity> profileById = new HashMap<>();
        profileRepository.findAllById(follows.stream().map(FollowEntity::getFriendUserId).toList())
                .forEach(profile -> profileById.put(profile.getId(), profile));

        return follows.stream()
                .map(follow -> profileById.get(follow.getFriendUserId()))
                .filter(profile -> profile != null && profile.isActive())
                .map(profile -> new FriendResponse(profile.getId(), profile.getNickname(), profile.getAvatarUrl()))
                .toList();
    }

    private boolean isAlreadyConnected(Long firstProfileId, Long secondProfileId) {
        return followRepository.existsByUserIdAndFriendUserId(firstProfileId, secondProfileId)
                || followRepository.existsByUserIdAndFriendUserId(secondProfileId, firstProfileId);
    }

    private ProfileEntity loadProfile(Long profileId) {
        return profileRepository.findById(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

    private ProfileEntity loadProfileForUpdate(Long profileId) {
        return profileRepository.findByIdForUpdate(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

    private void lockFriendPair(Long firstProfileId, Long secondProfileId) {
        Long lowerProfileId = Math.min(firstProfileId, secondProfileId);
        Long higherProfileId = Math.max(firstProfileId, secondProfileId);
        loadProfileForUpdate(lowerProfileId);
        if (!lowerProfileId.equals(higherProfileId)) {
            loadProfileForUpdate(higherProfileId);
        }
    }

    private String generateUniqueToken() {
        for (int attempt = 0; attempt < INVITE_TOKEN_RETRY_LIMIT; attempt++) {
            String token = UUID.randomUUID().toString().replace("-", "");
            if (!inviteLinkRepository.existsByToken(token)) {
                return token;
            }
        }
        throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
    }
}
