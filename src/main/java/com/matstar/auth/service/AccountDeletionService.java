package com.matstar.auth.service;

import com.matstar.auth.entity.ProfileEntity;
import com.matstar.auth.repository.AuthIdentityRepository;
import com.matstar.auth.repository.ProfileRepository;
import com.matstar.friend.repository.FollowRepository;
import com.matstar.friend.repository.InviteLinkRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.repository.IdempotencyRecordRepository;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.report.repository.ReportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AccountDeletionService {

    private final ProfileRepository profileRepository;
    private final AuthIdentityRepository authIdentityRepository;
    private final FollowRepository followRepository;
    private final InviteLinkRepository inviteLinkRepository;
    private final RatingRepository ratingRepository;
    private final ReportRepository reportRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final JdbcTemplate jdbcTemplate;

    @Transactional
    public void deleteAccount(Long profileId) {
        if (profileId == null) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }

        ProfileEntity profile = profileRepository.findByIdForUpdate(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));

        idempotencyRecordRepository.deleteByIdUserId(profileId);
        followRepository.deleteByUserIdOrFriendUserId(profileId, profileId);
        jdbcTemplate.update(
                "delete from blocks where blocker_id = ? or blocked_id = ?",
                profileId,
                profileId
        );
        inviteLinkRepository.deleteByInviterId(profileId);
        reportRepository.deleteByReporterId(profileId);
        ratingRepository.deleteByProfileId(profileId);
        authIdentityRepository.deleteByProfileId(profileId);
        profileRepository.delete(profile);
    }
}
