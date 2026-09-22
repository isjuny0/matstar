package com.matstar.auth.account.service;

import com.matstar.auth.token.service.RefreshTokenService;
import com.matstar.auth.login.domain.AppleRevocationTaskCreatedEvent;
import com.matstar.auth.login.service.AppleAuthorizationService;
import com.matstar.auth.login.service.AppleRevocationTaskStateService;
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
import java.util.Optional;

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
    private final AppleRevocationTaskStateService appleRevocationTaskStateService;
    private final ApplicationEventPublisher applicationEventPublisher;

    @Transactional
    public void deleteAccount(Long profileId) {
        if (profileId == null) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }

        ProfileEntity profile = profileRepository.findByIdForUpdate(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.UNAUTHORIZED));

        List<Long> ratingIds = ratingRepository.findIdsByProfileId(profileId);
        Optional<Long> appleRevocationTaskId = appleAuthorizationService.loadEncryptedRefreshToken(profileId)
                .map(appleRevocationTaskStateService::enqueue);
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
        appleRevocationTaskId.ifPresent(taskId ->
                applicationEventPublisher.publishEvent(new AppleRevocationTaskCreatedEvent(taskId)));
    }

    private void deleteRelatedReports(Long profileId, List<Long> ratingIds) {
        reportRepository.deleteByReporterId(profileId);
        reportRepository.deleteByTargetTypeAndTargetId(ReportTargetType.USER, profileId);
        if (!ratingIds.isEmpty()) {
            reportRepository.deleteByTargetTypeAndTargetIdIn(ReportTargetType.RATING, ratingIds);
        }
    }
}
