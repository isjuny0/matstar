package com.matstar.auth.admin.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.token.api.RefreshTokenRequest;
import com.matstar.auth.login.dto.SocialLoginRequest;
import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.identity.repository.AuthIdentityRepository;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.auth.token.repository.RefreshTokenRepository;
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
import com.matstar.support.AdminTestSession;
import jakarta.servlet.http.Cookie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("운영자 프로필")
class AdminProfileControllerTest {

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
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    @Test
    @DisplayName("사용자를 정지하고 해제할 수 있으며 정지 상태는 로그인과 기존 토큰 사용을 막는다")
    void suspendAndActivateProfile() throws Exception {
        // given
        AuthSession user = loginAndGetSession("invite-admin-suspend-user-token");

        // when
        mockMvc.perform(patch("/api/admin/profiles/{profileId}/suspend", user.profileId())
                        .with(AdminTestSession.login(mockMvc, objectMapper)))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        assertThat(profileRepository.findById(user.profileId()).orElseThrow().isActive()).isFalse();

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SocialLoginRequest(
                                AuthProvider.KAKAO,
                                "invite-admin-suspend-user-token"
                        ))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/ratings/me")
                        .header("Authorization", "Bearer " + user.accessToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(user.refreshToken()))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(patch("/api/admin/profiles/{profileId}/activate", user.profileId())
                        .with(AdminTestSession.login(mockMvc, objectMapper)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        assertThat(profileRepository.findById(user.profileId()).orElseThrow().isActive()).isTrue();

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SocialLoginRequest(
                                AuthProvider.KAKAO,
                                "invite-admin-suspend-user-token"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));
    }

    @Test
    @DisplayName("잘못된 운영자 세션이면 정지할 수 없다")
    void rejectInvalidAdminSession() throws Exception {
        // given
        AuthSession user = loginAndGetSession("invite-admin-invalid-token-user");

        // when
        mockMvc.perform(patch("/api/admin/profiles/{profileId}/suspend", user.profileId())
                        .cookie(new Cookie("MATSTAR_ADMIN_SESSION", "wrong-token")))
                // then
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("0 이하 프로필 ID는 정지하거나 해제할 수 없다")
    void rejectNonPositiveProfileId() throws Exception {
        // given

        // when
        mockMvc.perform(patch("/api/admin/profiles/{profileId}/suspend", 0)
                        .with(AdminTestSession.login(mockMvc, objectMapper)))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        mockMvc.perform(patch("/api/admin/profiles/{profileId}/activate", -1)
                        .with(AdminTestSession.login(mockMvc, objectMapper)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    private AuthSession loginAndGetSession(String externalToken) throws Exception {
        String requestBody = """
                {
                  "provider": "KAKAO",
                  "externalToken": "%s"
                }
                """.formatted(externalToken);

        String responseBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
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
