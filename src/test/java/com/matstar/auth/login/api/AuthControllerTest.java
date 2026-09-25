package com.matstar.auth.login.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.matstar.auth.login.dto.SocialLoginRequest;
import com.matstar.auth.token.dto.RefreshTokenRequest;
import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.login.infra.LocalAppleTokenClient;
import com.matstar.auth.identity.repository.AuthIdentityRepository;
import com.matstar.auth.login.repository.AppleRefreshTokenRepository;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.auth.token.repository.RefreshTokenRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import com.matstar.support.TestDatabaseCleaner;

import java.sql.Timestamp;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("인증 컨트롤러")
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private AuthIdentityRepository authIdentityRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private AppleRefreshTokenRepository appleRefreshTokenRepository;

    @Autowired
    private LocalAppleTokenClient localAppleTokenClient;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        TestDatabaseCleaner.clean(jdbcTemplate);
        localAppleTokenClient.clear();
    }

    @Test
    @DisplayName("카카오 로그인 시 프로필과 JWT를 생성한다")
    void loginCreatesProfileAndJwt() throws Exception {
        // given
        SocialLoginRequest request = new SocialLoginRequest(AuthProvider.KAKAO, "kakao-token-123");

        // when
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.accessToken").exists())
                .andExpect(jsonPath("$.content.refreshToken").exists())
                .andExpect(jsonPath("$.content.createdProfile").value(true))
                .andExpect(jsonPath("$.content.profile.nickname").value(org.hamcrest.Matchers.startsWith("kakao_")));

        assertThat(profileRepository.count()).isEqualTo(1);
        assertThat(authIdentityRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 토큰으로 다시 로그인하면 기존 인증 정보를 재사용한다")
    void loginWithSameTokenReusesIdentity() throws Exception {
        // given
        SocialLoginRequest request = new SocialLoginRequest(AuthProvider.KAKAO, "kakao-token-123");

        // when
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.createdProfile").value(true));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.createdProfile").value(false))
                .andExpect(jsonPath("$.content.refreshToken").exists());

        assertThat(profileRepository.findAll().get(0).getNickname()).startsWith("kakao_");
        assertThat(profileRepository.count()).isEqualTo(1);
        assertThat(authIdentityRepository.count()).isEqualTo(1);
        assertThat(refreshTokenRepository.countByProfileIdAndRevokedAtIsNull(profileRepository.findAll().get(0).getId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Apple 로그인은 직접 입력한 닉네임으로 프로필을 생성하고 재로그인에 재사용한다")
    void appleLoginCreatesAndReusesProfile() throws Exception {
        // given
        SocialLoginRequest firstRequest = new SocialLoginRequest(
                AuthProvider.APPLE,
                "apple-token-123",
                "맛스타 닉네임",
                "apple-code-123"
        );
        SocialLoginRequest repeatedRequest = new SocialLoginRequest(
                AuthProvider.APPLE,
                "apple-token-123",
                null,
                "apple-code-123"
        );

        // when
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(firstRequest)))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.createdProfile").value(true))
                .andExpect(jsonPath("$.content.profile.nickname").value("맛스타 닉네임"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(repeatedRequest)))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.createdProfile").value(false))
                .andExpect(jsonPath("$.content.profile.nickname").value("맛스타 닉네임"));

        assertThat(profileRepository.count()).isEqualTo(1);
        assertThat(authIdentityRepository.findAll())
                .singleElement()
                .satisfies(identity -> assertThat(identity.getProvider()).isEqualTo(AuthProvider.APPLE.name()));
        assertThat(appleRefreshTokenRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("Apple 신규 로그인에 닉네임이 없으면 인증 코드를 사용하지 않고 입력을 요구한다")
    void appleLoginRequiresDisplayNameForNewProfile() throws Exception {
        // given
        SocialLoginRequest request = new SocialLoginRequest(
                AuthProvider.APPLE,
                "apple-token-fallback",
                null,
                "apple-code-fallback"
        );

        // when / then
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("APPLE_DISPLAY_NAME_REQUIRED"));

        assertThat(profileRepository.count()).isZero();

        SocialLoginRequest retryWithNickname = new SocialLoginRequest(
                AuthProvider.APPLE,
                "apple-token-fallback",
                "직접 입력한 닉네임",
                "apple-code-fallback"
        );
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(retryWithNickname)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.createdProfile").value(true))
                .andExpect(jsonPath("$.content.profile.nickname").value("직접 입력한 닉네임"));
    }

    @Test
    @DisplayName("Apple refresh token이 없는 로그인에 인증 코드가 없으면 요청을 거부한다")
    void appleLoginRequiresAuthorizationCodeWhenRefreshTokenIsMissing() throws Exception {
        // given
        SocialLoginRequest request = new SocialLoginRequest(
                AuthProvider.APPLE,
                "apple-token-code-required",
                "Apple 사용자"
        );

        // when / then
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("APPLE_AUTHORIZATION_CODE_REQUIRED"));

        assertThat(profileRepository.count()).isZero();
    }

    @Test
    @DisplayName("Apple 응답에 refresh token이 없으면 계정을 만들지 않는다")
    void appleLoginRejectsMissingRefreshToken() throws Exception {
        SocialLoginRequest request = new SocialLoginRequest(
                AuthProvider.APPLE,
                "apple-token-no-refresh",
                "Apple 사용자",
                "apple-code-no-refresh#missing-refresh"
        );

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("APPLE_REFRESH_TOKEN_REQUIRED"));

        assertThat(profileRepository.count()).isZero();
        assertThat(appleRefreshTokenRepository.count()).isZero();
    }

    @Test
    @DisplayName("Apple identity token과 authorization code의 사용자가 다르면 로그인을 거부한다")
    void appleLoginRejectsMismatchedAuthorizationCodeIdentity() throws Exception {
        // given
        SocialLoginRequest request = new SocialLoginRequest(
                AuthProvider.APPLE,
                "apple-token-user-a",
                "Apple 사용자",
                "apple-code-user-b"
        );

        // when / then
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        assertThat(profileRepository.count()).isZero();
        assertThat(appleRefreshTokenRepository.count()).isZero();
    }

    @Test
    @DisplayName("provider가 없으면 요청을 거부한다")
    void loginRejectsMissingProvider() throws Exception {
        // given
        String requestBody = """
                {
                  "externalToken": "kakao-token-123"
                }
                """;

        // when
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("externalToken이 없으면 요청을 거부한다")
    void loginRejectsMissingExternalToken() throws Exception {
        // given
        String requestBody = """
                {
                  "provider": "KAKAO"
                }
                """;

        // when
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("잘못된 JSON 바디는 요청을 거부한다")
    void loginRejectsMalformedJson() throws Exception {
        // when
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"KAKAO\""))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("잘못된 외부 토큰은 거부한다")
    void loginRejectsInvalidExternalToken() throws Exception {
        // given
        SocialLoginRequest request = new SocialLoginRequest(AuthProvider.KAKAO, "invalid-token");

        // when
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                // then
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("refresh token으로 access token을 재발급한다")
    void refreshTokenIssuesNewAccessToken() throws Exception {
        // given
        AuthSession session = loginAndGetSession("kakao-token-refresh");

        // when
        String responseBody = mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(session.refreshToken()))))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.accessToken").exists())
                .andExpect(jsonPath("$.content.expiresAt").exists())
                .andExpect(jsonPath("$.content.refreshToken").exists())
                .andExpect(jsonPath("$.content.tokenType").doesNotExist())
                .andExpect(jsonPath("$.content.createdProfile").doesNotExist())
                .andExpect(jsonPath("$.content.profile").doesNotExist())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(refreshTokenRepository.countByProfileIdAndRevokedAtIsNull(session.profileId())).isEqualTo(1);
        assertThat(objectMapper.readTree(responseBody).path("content").path("refreshToken").asText())
                .isNotEqualTo(session.refreshToken());

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(session.refreshToken()))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("만료된 refresh token은 재발급을 거부한다")
    void refreshRejectsExpiredToken() throws Exception {
        // given
        AuthSession session = loginAndGetSession("kakao-token-expired-refresh");
        jdbcTemplate.update(
                "update refresh_tokens set expires_at = ? where profile_id = ?",
                Timestamp.from(Instant.now().minusSeconds(1)),
                session.profileId()
        );

        // when
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(session.refreshToken()))))
                // then
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("공백 refresh token으로 갱신 요청하면 거부한다")
    void refreshRejectsBlankRefreshToken() throws Exception {
        // when
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(" "))))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("로그아웃하면 refresh token은 다시 사용할 수 없다")
    void logoutRevokesRefreshToken() throws Exception {
        // given
        AuthSession session = loginAndGetSession("kakao-token-logout");

        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(session.refreshToken()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        // when
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(session.refreshToken()))))
                // then
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("이미 철회되었거나 존재하지 않는 refresh token 로그아웃도 성공한다")
    void logoutIsIdempotent() throws Exception {
        // given
        AuthSession session = loginAndGetSession("kakao-token-idempotent-logout");

        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(session.refreshToken()))))
                .andExpect(status().isOk());

        // when
        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(session.refreshToken()))))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest("unknown-refresh-token"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));
    }

    private AuthSession loginAndGetSession(String externalToken) throws Exception {
        SocialLoginRequest request = new SocialLoginRequest(AuthProvider.KAKAO, externalToken);

        String responseBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode content = objectMapper.readTree(responseBody).path("content");
        return new AuthSession(
                content.path("profile").path("id").asLong(),
                content.path("accessToken").asText(),
                content.path("refreshToken").asText()
        );
    }

    private record AuthSession(Long profileId, String accessToken, String refreshToken) {
    }
}
