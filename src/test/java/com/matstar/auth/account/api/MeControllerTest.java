package com.matstar.auth.account.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.token.dto.RefreshTokenRequest;
import com.matstar.auth.login.dto.SocialLoginRequest;
import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.login.infra.LocalAppleTokenClient;
import com.matstar.auth.login.repository.AppleRefreshTokenRepository;
import com.matstar.auth.login.repository.AppleRevocationTaskRepository;
import com.matstar.auth.login.entity.AppleRevocationTaskStatus;
import com.matstar.auth.login.service.AppleRevocationTaskService;
import com.matstar.auth.identity.repository.AuthIdentityRepository;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.friend.repository.FollowRepository;
import com.matstar.friend.repository.InviteLinkRepository;
import com.matstar.rating.api.dto.RatingCreateRequest;
import com.matstar.rating.repository.IdempotencyRecordRepository;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.report.api.dto.ReportCreateRequest;
import com.matstar.report.domain.ReportTargetType;
import com.matstar.report.repository.ReportRepository;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import com.matstar.support.TestDatabaseCleaner;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("내 계정")
class MeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private AuthIdentityRepository authIdentityRepository;

    @Autowired
    private FollowRepository followRepository;

    @Autowired
    private InviteLinkRepository inviteLinkRepository;

    @Autowired
    private RatingRepository ratingRepository;

    @Autowired
    private ReportRepository reportRepository;

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @Autowired
    private RestaurantRepository restaurantRepository;

    @Autowired
    private AppleRefreshTokenRepository appleRefreshTokenRepository;

    @Autowired
    private AppleRevocationTaskRepository appleRevocationTaskRepository;

    @Autowired
    private AppleRevocationTaskService appleRevocationTaskService;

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
    @DisplayName("계정을 탈퇴하면 관련 데이터가 삭제되고 기존 토큰은 더 이상 사용할 수 없다")
    void deleteAccountRemovesRelatedDataAndInvalidatesToken() throws Exception {
        // given
        AuthSession owner = loginAndGetSession("friend-account-delete-owner");
        AuthSession friend = loginAndGetSession("friend-account-delete-friend");
        String inviteToken = createInviteToken(owner.accessToken());
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "account-delete-restaurant",
                "탈퇴 검증 식당",
                "한식",
                "부산",
                35.1796,
                129.0756
        ));

        mockMvc.perform(post("/api/invites/{token}/accept", inviteToken)
                        .header("Authorization", "Bearer " + friend.accessToken()))
                .andExpect(status().isOk());

        Long ownerRatingId = postRating(owner.accessToken(), restaurant.getId(), "rating-account-delete-key");
        createReport(owner.accessToken(), ReportTargetType.USER, friend.profileId());
        createReport(friend.accessToken(), ReportTargetType.USER, owner.profileId());
        createReport(friend.accessToken(), ReportTargetType.RATING, ownerRatingId);
        jdbcTemplate.update(
                "insert into blocks (blocker_id, blocked_id, created_at) values (?, ?, current_timestamp), (?, ?, current_timestamp)",
                owner.profileId(), friend.profileId(),
                friend.profileId(), owner.profileId()
        );

        // when
        mockMvc.perform(delete("/api/me")
                        .header("Authorization", "Bearer " + owner.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.appleConnectionStatus").value("NOT_APPLICABLE"));

        assertThat(profileRepository.count()).isEqualTo(1);
        assertThat(authIdentityRepository.count()).isEqualTo(1);
        assertThat(followRepository.count()).isEqualTo(0);
        assertThat(inviteLinkRepository.count()).isEqualTo(0);
        assertThat(ratingRepository.count()).isEqualTo(0);
        assertThat(reportRepository.count()).isEqualTo(0);
        assertThat(idempotencyRecordRepository.count()).isEqualTo(0);

        mockMvc.perform(get("/api/ratings/me")
                        .header("Authorization", "Bearer " + owner.accessToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(owner.refreshToken()))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("탈퇴한 외부 계정은 다시 로그인하면 새 프로필을 만든다")
    void loginAfterAccountDeletionCreatesNewProfile() throws Exception {
        // given
        String externalToken = "friend-account-delete-relogin";
        AuthSession deletedAccount = loginAndGetSession(externalToken);

        mockMvc.perform(delete("/api/me")
                        .header("Authorization", "Bearer " + deletedAccount.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.appleConnectionStatus").value("NOT_APPLICABLE"));

        // when
        String responseBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SocialLoginRequest(AuthProvider.KAKAO, externalToken))))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.content.createdProfile").value(true))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long newProfileId = objectMapper.readTree(responseBody).path("content").path("profile").path("id").asLong();
        assertThat(newProfileId).isNotEqualTo(deletedAccount.profileId());
        assertThat(profileRepository.count()).isEqualTo(1);
        assertThat(authIdentityRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("Apple 계정은 탈퇴 후 새 표시명으로 다시 로그인하면 새 프로필을 만든다")
    void appleLoginAfterAccountDeletionCreatesNewProfileWithDisplayName() throws Exception {
        // given
        AuthSession deletedAccount = loginAppleAndGetSession(
                "apple-token-delete",
                "apple-code-delete",
                "Apple 사용자"
        );

        mockMvc.perform(delete("/api/me")
                        .header("Authorization", "Bearer " + deletedAccount.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.appleConnectionStatus").value("REVOKED"));

        assertThat(appleRefreshTokenRepository.count()).isZero();
        assertThat(appleRevocationTaskRepository.count()).isZero();
        assertThat(localAppleTokenClient.revokedRefreshTokens()).containsExactly("apple-refresh-delete");

        // when
        String responseBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SocialLoginRequest(
                                AuthProvider.APPLE,
                                "apple-token-delete",
                                "재가입 사용자",
                                "apple-code-delete#rejoin"
                        ))))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.createdProfile").value(true))
                .andExpect(jsonPath("$.content.profile.nickname").value("재가입 사용자"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long newProfileId = objectMapper.readTree(responseBody).path("content").path("profile").path("id").asLong();
        assertThat(newProfileId).isNotEqualTo(deletedAccount.profileId());
    }

    @Test
    @DisplayName("손상된 Apple refresh token이 있어도 계정 탈퇴를 완료한다")
    void deleteAppleAccountCompletesWhenRefreshTokenDecryptionFails() throws Exception {
        // given
        AuthSession owner = loginAppleAndGetSession(
                "apple-token-corrupted",
                "apple-code-corrupted",
                "Apple 사용자"
        );
        jdbcTemplate.update(
                "update apple_refresh_tokens set encrypted_refresh_token = ? where profile_id = ?",
                "corrupted-refresh-token",
                owner.profileId()
        );

        // when
        mockMvc.perform(delete("/api/me")
                        .header("Authorization", "Bearer " + owner.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.appleConnectionStatus").value("MANUAL_REQUIRED"));

        assertThat(profileRepository.findById(owner.profileId())).isEmpty();
        assertThat(appleRefreshTokenRepository.count()).isZero();
        assertThat(appleRevocationTaskRepository.count()).isZero();
        assertThat(localAppleTokenClient.revokedRefreshTokens()).isEmpty();
    }

    @Test
    @DisplayName("Apple refresh token이 없는 기존 계정은 탈퇴 후 직접 해제를 안내한다")
    void deleteAppleAccountWithoutStoredTokenRequiresManualRevocation() throws Exception {
        AuthSession owner = loginAppleAndGetSession("apple-token-legacy", "apple-code-legacy", "Apple 사용자");
        appleRefreshTokenRepository.deleteById(owner.profileId());

        mockMvc.perform(delete("/api/me")
                        .header("Authorization", "Bearer " + owner.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.appleConnectionStatus").value("MANUAL_REQUIRED"));

        assertThat(profileRepository.findById(owner.profileId())).isEmpty();
        assertThat(appleRevocationTaskRepository.count()).isZero();
        assertThat(localAppleTokenClient.revokedRefreshTokens()).isEmpty();
    }

    @Test
    @DisplayName("Apple 연결 철회가 실패하면 탈퇴는 완료하고 철회 작업을 재시도한다")
    void deleteAppleAccountRetriesAuthorizationRevocationAfterFailure() throws Exception {
        // given
        AuthSession owner = loginAppleAndGetSession(
                "apple-token-retry",
                "apple-code-retry",
                "Apple 사용자"
        );
        localAppleTokenClient.failRevocations();

        // when
        mockMvc.perform(delete("/api/me")
                        .header("Authorization", "Bearer " + owner.accessToken()))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.appleConnectionStatus").value("RETRYING"));

        assertThat(profileRepository.findById(owner.profileId())).isEmpty();
        assertThat(appleRevocationTaskRepository.findAll())
                .singleElement()
                .satisfies(task -> {
                    assertThat(task.getStatus()).isEqualTo(AppleRevocationTaskStatus.PENDING);
                    assertThat(task.getAttemptCount()).isEqualTo(1);
                });

        localAppleTokenClient.allowRevocations();
        jdbcTemplate.update(
                "update apple_revocation_tasks set next_attempt_at = current_timestamp where status = 'PENDING'"
        );

        appleRevocationTaskService.retryDueTasks();

        assertThat(appleRevocationTaskRepository.count()).isZero();
        assertThat(localAppleTokenClient.revokedRefreshTokens()).containsExactly("apple-refresh-retry");
    }

    @Test
    @DisplayName("Apple 연결 해제가 영구 거절되면 탈퇴는 완료하고 보관 토큰을 즉시 삭제한다")
    void deleteAppleAccountDiscardsTokenAfterPermanentFailure() throws Exception {
        AuthSession owner = loginAppleAndGetSession("apple-token-rejected", "apple-code-rejected", "Apple 사용자");
        localAppleTokenClient.rejectRevocations();

        mockMvc.perform(delete("/api/me")
                        .header("Authorization", "Bearer " + owner.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.appleConnectionStatus").value("MANUAL_REQUIRED"));

        assertThat(profileRepository.findById(owner.profileId())).isEmpty();
        assertThat(appleRefreshTokenRepository.count()).isZero();
        assertThat(appleRevocationTaskRepository.count()).isZero();
    }

    @Test
    @DisplayName("Apple 연결 해제의 일시적 실패가 세 번 반복되면 보관 토큰을 삭제한다")
    void deleteAppleAccountDiscardsTokenAfterRetryLimit() throws Exception {
        AuthSession owner = loginAppleAndGetSession("apple-token-exhausted", "apple-code-exhausted", "Apple 사용자");
        localAppleTokenClient.failRevocations();

        mockMvc.perform(delete("/api/me")
                        .header("Authorization", "Bearer " + owner.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.appleConnectionStatus").value("RETRYING"));

        for (int attempt = 0; attempt < 2; attempt++) {
            jdbcTemplate.update("update apple_revocation_tasks set next_attempt_at = current_timestamp where status = 'PENDING'");
            appleRevocationTaskService.retryDueTasks();
        }

        assertThat(appleRefreshTokenRepository.count()).isZero();
        assertThat(appleRevocationTaskRepository.count()).isZero();
        assertThat(localAppleTokenClient.revokedRefreshTokens()).isEmpty();
    }

    private Long postRating(String accessToken, Long restaurantId, String idempotencyKey) throws Exception {
        RatingCreateRequest request = new RatingCreateRequest(restaurantId, BigDecimal.valueOf(4.0), "탈퇴 검증");
        String responseBody = mockMvc.perform(post("/api/ratings")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return objectMapper.readTree(responseBody).path("content").path("id").asLong();
    }

    private void createReport(String accessToken, ReportTargetType targetType, Long targetId) throws Exception {
        ReportCreateRequest request = new ReportCreateRequest(targetType, targetId, "탈퇴 검증 신고");
        mockMvc.perform(post("/api/reports")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());
    }

    private String createInviteToken(String accessToken) throws Exception {
        String responseBody = mockMvc.perform(post("/api/invites")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return objectMapper.readTree(responseBody)
                .path("content")
                .path("token")
                .asText();
    }

    private AuthSession loginAndGetSession(String externalToken) throws Exception {
        SocialLoginRequest request = new SocialLoginRequest(AuthProvider.KAKAO, externalToken);

        return loginAndGetSession(request);
    }

    private AuthSession loginAppleAndGetSession(
            String externalToken,
            String authorizationCode,
            String nickname
    ) throws Exception {
        SocialLoginRequest request = new SocialLoginRequest(
                AuthProvider.APPLE,
                externalToken,
                nickname,
                authorizationCode
        );

        return loginAndGetSession(request);
    }

    private AuthSession loginAndGetSession(SocialLoginRequest request) throws Exception {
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
