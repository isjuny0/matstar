package com.matstar.auth.login.service;

import com.matstar.auth.login.dto.AuthLoginResponse;
import com.matstar.auth.login.dto.AuthProfileResponse;
import com.matstar.auth.identity.service.AuthIdentityService;
import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.login.domain.SocialPrincipal;
import com.matstar.auth.login.domain.SocialTokenVerifier;
import com.matstar.auth.login.service.AuthService;
import com.matstar.auth.token.service.RefreshTokenService;
import com.matstar.auth.identity.entity.AuthIdentityEntity;
import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.profile.entity.ProfileStatus;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("인증 서비스")
class AuthServiceTest {

    @Mock
    private SocialTokenVerifier kakaoTokenVerifier;

    @Mock
    private AuthIdentityService authIdentityService;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private AppleAuthorizationService appleAuthorizationService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        when(kakaoTokenVerifier.provider()).thenReturn(AuthProvider.KAKAO);
        authService = new AuthService(
                List.of(kakaoTokenVerifier),
                authIdentityService,
                refreshTokenService,
                appleAuthorizationService
        );
        ReflectionTestUtils.invokeMethod(authService, "initializeTokenVerifiers");
    }

    @Test
    @DisplayName("첫 로그인 저장 중 충돌이 나면 새 트랜잭션에서 기존 계정을 재조회한다")
    void loginReloadsExistingIdentityAfterUniqueConstraintViolation() {
        // given
        SocialPrincipal principal = new SocialPrincipal("subject-1", "카카오닉네임", null);
        ProfileEntity existingProfile = new ProfileEntity("카카오닉네임", null, ProfileStatus.ACTIVE);
        ReflectionTestUtils.setField(existingProfile, "id", 10L);
        AuthIdentityEntity existingIdentity = new AuthIdentityEntity(existingProfile, AuthProvider.KAKAO.name(), principal.subject());

        AuthLoginResponse expectedResponse = new AuthLoginResponse(
                "access-token",
                "Bearer",
                Instant.parse("2026-07-24T00:00:00Z"),
                false,
                new AuthProfileResponse(10L, "카카오닉네임", null),
                "refresh-token"
        );

        when(kakaoTokenVerifier.verify("kakao-token")).thenReturn(principal);
        when(authIdentityService.findByProviderAndProviderSubject(AuthProvider.KAKAO.name(), principal.subject()))
                .thenReturn(Optional.empty());
        when(authIdentityService.createIdentity(any(ProfileEntity.class), eq(AuthProvider.KAKAO.name()), eq(principal.subject())))
                .thenThrow(new DataIntegrityViolationException("duplicate"));
        when(authIdentityService.loadIdentityAfterConflict(AuthProvider.KAKAO.name(), principal.subject()))
                .thenReturn(existingIdentity);
        when(refreshTokenService.issueLoginResponse(existingProfile, AuthProvider.KAKAO, false))
                .thenReturn(expectedResponse);

        // when
        AuthLoginResponse response = authService.login(AuthProvider.KAKAO, "kakao-token");

        // then
        assertThat(response).isEqualTo(expectedResponse);
        verify(authIdentityService).createIdentity(any(ProfileEntity.class), eq(AuthProvider.KAKAO.name()), eq(principal.subject()));
        verify(authIdentityService).loadIdentityAfterConflict(AuthProvider.KAKAO.name(), principal.subject());
        verify(refreshTokenService).issueLoginResponse(existingProfile, AuthProvider.KAKAO, false);
    }

    @Test
    @DisplayName("알 수 없는 provider는 거부한다")
    void loginRejectsUnknownProvider() {
        // when / then
        assertThatThrownBy(() -> authService.login(AuthProvider.APPLE, "kakao-token"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getErrorCode()).isEqualTo(GlobalErrorCode.BAD_REQUEST));
        verify(authIdentityService, never()).findByProviderAndProviderSubject(any(), any());
    }
}
