package com.matstar.auth.account.service;

import com.matstar.auth.token.service.RefreshTokenService;
import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.identity.repository.AuthIdentityRepository;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.friend.repository.BlockRepository;
import com.matstar.friend.repository.FollowRepository;
import com.matstar.friend.repository.InviteLinkRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.repository.IdempotencyRecordRepository;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.report.repository.ReportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AccountDeletionService {

    private final ProfileRepository profileRepository;
    private final AuthIdentityRepository authIdentityRepository;
    private final RefreshTokenService refreshTokenService;
    private final FollowRepository followRepository;
    private final InviteLinkRepository inviteLinkRepository;
    private final RatingRepository ratingRepository;
    private final ReportRepository reportRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final BlockRepository blockRepository;

    @Transactional
    public void deleteAccount(Long profileId) {
        if (profileId == null) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }

        ProfileEntity profile = profileRepository.findByIdForUpdate(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));

        refreshTokenService.revokeByProfileId(profileId);
        idempotencyRecordRepository.deleteByIdUserId(profileId);
        followRepository.deleteByUserIdOrFriendUserId(profileId, profileId);
        blockRepository.deleteByProfileIdInEitherDirection(profileId);
        inviteLinkRepository.deleteByInviterId(profileId);
        reportRepository.deleteByReporterId(profileId);
        ratingRepository.deleteByProfileId(profileId);
        authIdentityRepository.deleteByProfileId(profileId);
        profileRepository.delete(profile);
    }
}
