package com.matstar.auth.account.service;

import com.matstar.auth.token.service.RefreshTokenService;
import com.matstar.auth.login.domain.AppleAccountDeletedEvent;
import com.matstar.auth.login.service.AppleAuthorizationService;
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
import com.matstar.report.domain.ReportTargetType;
import com.matstar.report.repository.ReportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;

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
    private final AppleAuthorizationService appleAuthorizationService;
    private final ApplicationEventPublisher applicationEventPublisher;

    @Transactional
    public void deleteAccount(Long profileId) {
        if (profileId == null) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }

        ProfileEntity profile = profileRepository.findByIdForUpdate(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));

        List<Long> ratingIds = ratingRepository.findIdsByProfileId(profileId);
        String appleRefreshToken = appleAuthorizationService.loadRefreshTokenForRevocation(profileId).orElse(null);
        refreshTokenService.revokeByProfileId(profileId);
        idempotencyRecordRepository.deleteByIdUserId(profileId);
        followRepository.deleteByProfileIdInEitherDirection(profileId);
        blockRepository.deleteByProfileIdInEitherDirection(profileId);
        inviteLinkRepository.deleteByInviterId(profileId);
        deleteRelatedReports(profileId, ratingIds);
        ratingRepository.deleteByProfileId(profileId);
        authIdentityRepository.deleteByProfileId(profileId);
        appleAuthorizationService.deleteRefreshToken(profileId);
        profileRepository.delete(profile);
        if (appleRefreshToken != null) {
            applicationEventPublisher.publishEvent(new AppleAccountDeletedEvent(appleRefreshToken));
        }
    }

    private void deleteRelatedReports(Long profileId, List<Long> ratingIds) {
        reportRepository.deleteByReporterId(profileId);
        reportRepository.deleteByTargetTypeAndTargetId(ReportTargetType.USER, profileId);
        if (!ratingIds.isEmpty()) {
            reportRepository.deleteByTargetTypeAndTargetIdIn(ReportTargetType.RATING, ratingIds);
        }
    }
}
