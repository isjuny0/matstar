package com.matstar.auth.account.service;

import com.matstar.auth.identity.repository.AuthIdentityRepository;
import com.matstar.auth.login.service.AppleAuthorizationService;
import com.matstar.auth.login.service.AppleRevocationTaskStateService;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.auth.token.service.RefreshTokenService;
import com.matstar.friend.repository.BlockRepository;
import com.matstar.friend.repository.FollowRepository;
import com.matstar.friend.repository.InviteLinkRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.repository.IdempotencyRecordRepository;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.report.repository.ReportRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("계정 탈퇴 서비스")
class AccountDeletionServiceTest {

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private AuthIdentityRepository authIdentityRepository;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private FollowRepository followRepository;

    @Mock
    private InviteLinkRepository inviteLinkRepository;

    @Mock
    private RatingRepository ratingRepository;

    @Mock
    private ReportRepository reportRepository;

    @Mock
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @Mock
    private BlockRepository blockRepository;

    @Mock
    private AppleAuthorizationService appleAuthorizationService;

    @Mock
    private AppleRevocationTaskStateService appleRevocationTaskStateService;

    @Mock
    private ApplicationEventPublisher applicationEventPublisher;

    private AccountDeletionService accountDeletionService;

    @BeforeEach
    void setUp() {
        accountDeletionService = new AccountDeletionService(
                profileRepository,
                authIdentityRepository,
                refreshTokenService,
                followRepository,
                inviteLinkRepository,
                ratingRepository,
                reportRepository,
                idempotencyRecordRepository,
                blockRepository,
                appleAuthorizationService,
                appleRevocationTaskStateService,
                applicationEventPublisher
        );
    }

    @Test
    @DisplayName("이미 삭제된 프로필의 탈퇴 요청은 인증 오류로 처리한다")
    void deleteAccountReturnsUnauthorizedWhenProfileWasAlreadyDeleted() {
        // given
        when(profileRepository.findByIdForUpdate(1L)).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> accountDeletionService.deleteAccount(1L))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getErrorCode())
                        .isEqualTo(GlobalErrorCode.UNAUTHORIZED));
    }
}
