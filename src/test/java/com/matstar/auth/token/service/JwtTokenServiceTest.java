package com.matstar.auth.token.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.token.config.AuthProperties;
import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.profile.entity.ProfileStatus;
import com.matstar.auth.token.service.JwtTokenService;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.springframework.dao.DataAccessResourceFailureException;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("JWT 토큰 서비스")
class JwtTokenServiceTest {

    @Mock
    private ProfileRepository profileRepository;

    @Test
    @DisplayName("프로필 조회 중 내부 오류가 나면 INTERNAL_SERVER_ERROR로 처리한다")
    void validateAccessTokenReturnsInternalServerErrorWhenProfileLookupFails() {
        // given
        JwtTokenService jwtTokenService = createJwtTokenService();
        ProfileEntity profile = createProfile(10L);
        String accessToken = jwtTokenService.createAccessToken(profile).value();
        when(profileRepository.findById(10L))
                .thenThrow(new DataAccessResourceFailureException("db down"));

        // when / then
        assertThatThrownBy(() -> jwtTokenService.validateAccessToken(accessToken))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getErrorCode())
                        .isEqualTo(GlobalErrorCode.INTERNAL_SERVER_ERROR));
    }

    @Test
    @DisplayName("잘못된 토큰 형식은 UNAUTHORIZED로 처리한다")
    void validateAccessTokenReturnsUnauthorizedWhenTokenIsMalformed() {
        // given
        JwtTokenService jwtTokenService = createJwtTokenService();

        // when / then
        assertThatThrownBy(() -> jwtTokenService.validateAccessToken("not-a-jwt"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getErrorCode())
                        .isEqualTo(GlobalErrorCode.UNAUTHORIZED));
    }

    @Test
    @DisplayName("비활성 프로필 토큰은 FORBIDDEN으로 처리한다")
    void validateAccessTokenReturnsForbiddenWhenProfileIsInactive() {
        // given
        JwtTokenService jwtTokenService = createJwtTokenService();
        ProfileEntity profile = createProfile(10L);
        profile.suspend();
        String accessToken = jwtTokenService.createAccessToken(profile).value();
        when(profileRepository.findById(10L)).thenReturn(java.util.Optional.of(profile));

        // when / then
        assertThatThrownBy(() -> jwtTokenService.validateAccessToken(accessToken))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getErrorCode())
                        .isEqualTo(GlobalErrorCode.FORBIDDEN));
    }

    private JwtTokenService createJwtTokenService() {
        AuthProperties authProperties = new AuthProperties(
                "test-secret",
                "test-issuer",
                Duration.ofHours(1),
                Duration.ofDays(30),
                null,
                null,
                null,
                null,
                null
        );
        return new JwtTokenService(authProperties, new ObjectMapper(), profileRepository);
    }

    private ProfileEntity createProfile(Long id) {
        ProfileEntity profile = new ProfileEntity("테스트", null, ProfileStatus.ACTIVE);
        ReflectionTestUtils.setField(profile, "id", id);
        return profile;
    }
}
