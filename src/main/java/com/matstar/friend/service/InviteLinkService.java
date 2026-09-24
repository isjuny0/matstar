package com.matstar.friend.service;

import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.friend.api.dto.InviteLinkResponse;
import com.matstar.friend.entity.FollowEntity;
import com.matstar.friend.entity.InviteLinkEntity;
import com.matstar.friend.repository.BlockRepository;
import com.matstar.friend.repository.FollowRepository;
import com.matstar.friend.repository.InviteLinkRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class InviteLinkService {

    private static final Duration INVITE_LINK_TTL = Duration.ofHours(72);
    private static final int INVITE_LINK_MAX_USES = 10;
    private static final int INVITE_TOKEN_RETRY_LIMIT = 10;

    private final ProfileRepository profileRepository;
    private final InviteLinkRepository inviteLinkRepository;
    private final FollowRepository followRepository;
    private final BlockRepository blockRepository;

    @Transactional
    public InviteLinkResponse createInviteLink(Long inviterProfileId) {
        loadProfileForUpdate(inviterProfileId);

        Instant now = Instant.now();
        InviteLinkEntity activeInviteLink = findActiveInviteLink(inviterProfileId, now);
        if (activeInviteLink != null) {
            return toResponse(activeInviteLink);
        }

        InviteLinkEntity inviteLink = new InviteLinkEntity(
                inviterProfileId,
                generateUniqueToken(),
                now.plus(INVITE_LINK_TTL),
                INVITE_LINK_MAX_USES
        );
        InviteLinkEntity savedInviteLink = inviteLinkRepository.save(inviteLink);
        return toResponse(savedInviteLink);
    }

    @Transactional(readOnly = true)
    public InviteLinkResponse getCurrentInviteLink(Long inviterProfileId) {
        loadProfile(inviterProfileId);
        InviteLinkEntity activeInviteLink = findActiveInviteLink(inviterProfileId, Instant.now());
        return activeInviteLink == null ? null : toResponse(activeInviteLink);
    }

    @Transactional
    public boolean acceptInviteLink(Long accepterProfileId, String token) {
        ProfileEntity accepterProfile = loadProfile(accepterProfileId);
        InviteLinkEntity inviteLink = loadInviteLink(token);
        Long inviterProfileId = validateAcceptableInvitation(accepterProfile, inviteLink);

        lockFriendPair(inviterProfileId, accepterProfile.getId());
        validateInvitationIsNotBlocked(inviterProfileId, accepterProfile.getId());
        if (isAlreadyConnected(inviterProfileId, accepterProfileId)) {
            return false;
        }

        validateInviteLinkStatus(inviteLink);

        try {
            createBidirectionalFriendRelation(inviterProfileId, accepterProfileId, inviteLink);
        } catch (DataIntegrityViolationException ex) {
            if (isAlreadyConnected(inviterProfileId, accepterProfileId)) {
                return false;
            }
            throw new ApiException(GlobalErrorCode.CONFLICT);
        }
        return true;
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

    private boolean isAlreadyConnected(Long firstProfileId, Long secondProfileId) {
        return followRepository.existsByUserIdAndFriendUserId(firstProfileId, secondProfileId)
                || followRepository.existsByUserIdAndFriendUserId(secondProfileId, firstProfileId);
    }

    private InviteLinkEntity loadInviteLink(String token) {
        return inviteLinkRepository.findByTokenForUpdate(token)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

    private InviteLinkEntity findActiveInviteLink(Long inviterProfileId, Instant now) {
        return inviteLinkRepository.findActiveByInviterId(inviterProfileId, now, PageRequest.of(0, 1))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private InviteLinkResponse toResponse(InviteLinkEntity inviteLink) {
        return new InviteLinkResponse(
                inviteLink.getToken(),
                inviteLink.getExpiresAt(),
                inviteLink.getMaxUses(),
                inviteLink.getUseCount()
        );
    }

    private Long validateAcceptableInvitation(ProfileEntity accepterProfile, InviteLinkEntity inviteLink) {
        Long inviterProfileId = inviteLink.getInviterId();
        if (inviterProfileId.equals(accepterProfile.getId())) {
            throw new ApiException(GlobalErrorCode.OWN_INVITE_LINK);
        }
        return inviterProfileId;
    }

    private void validateInvitationIsNotBlocked(Long inviterProfileId, Long accepterProfileId) {
        if (blockRepository.existsBetween(inviterProfileId, accepterProfileId)) {
            throw new ApiException(GlobalErrorCode.FORBIDDEN);
        }
    }

    private void validateInviteLinkStatus(InviteLinkEntity inviteLink) {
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
    }

    private void createBidirectionalFriendRelation(
            Long inviterProfileId,
            Long accepterProfileId,
            InviteLinkEntity inviteLink
    ) {
        followRepository.save(new FollowEntity(inviterProfileId, accepterProfileId));
        followRepository.save(new FollowEntity(accepterProfileId, inviterProfileId));
        inviteLink.incrementUseCount();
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
