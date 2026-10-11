package com.matstar.auth.admin.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.admin.api.dto.AdminLoginRequest;
import com.matstar.support.AdminTestSession;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("관리자 인증")
class AdminAuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("관리자는 로그인한 세션으로 현재 정보를 조회할 수 있다")
    void loginCreatesSessionForCurrentAdmin() throws Exception {
        // given
        AdminLoginRequest request = new AdminLoginRequest("admin@example.com", "test-admin-password");

        // when
        Cookie sessionCookie = mockMvc.perform(post("/api/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                // then
                .andExpect(status().isOk())
                .andExpect(cookie().httpOnly(AdminAuthController.SESSION_COOKIE_NAME, true))
                .andExpect(jsonPath("$.content.email").value("admin@example.com"))
                .andExpect(jsonPath("$.content.adminUserId").isNumber())
                .andExpect(jsonPath("$.content.expiresAt").isNotEmpty())
                .andExpect(jsonPath("$.content.csrfToken").isNotEmpty())
                .andReturn()
                .getResponse()
                .getCookie(AdminAuthController.SESSION_COOKIE_NAME);

        assertThat(sessionCookie.getSecure()).isTrue();
        assertThat(sessionCookie.getPath()).isEqualTo("/api/admin");

        mockMvc.perform(get("/api/admin/auth/me").cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.email").value("admin@example.com"))
                .andExpect(jsonPath("$.content.adminUserId").isNumber())
                .andExpect(jsonPath("$.content.expiresAt").value(nullValue()))
                .andExpect(jsonPath("$.content.csrfToken").value(nullValue()));
    }

    @Test
    @DisplayName("로그아웃한 관리자 세션은 더 이상 사용할 수 없다")
    void logoutRevokesAdminSession() throws Exception {
        // given
        AdminTestSession.AdminSession session = AdminTestSession.login(mockMvc, objectMapper);

        // when
        mockMvc.perform(post("/api/admin/auth/logout").with(session))
                // then
                .andExpect(status().isOk())
                .andExpect(cookie().maxAge(AdminAuthController.SESSION_COOKIE_NAME, 0));

        mockMvc.perform(get("/api/admin/auth/me").cookie(session.cookie()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("CSRF 토큰 없이 관리자 상태 변경 요청을 보낼 수 없다")
    void logoutRejectsMissingCsrfToken() throws Exception {
        // given
        AdminTestSession.AdminSession session = AdminTestSession.login(mockMvc, objectMapper);

        // when / then
        mockMvc.perform(post("/api/admin/auth/logout").cookie(session.cookie()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("잘못된 CSRF 토큰은 거부하지만 관리자 세션은 유지한다")
    void logoutRejectsInvalidCsrfTokenWithoutRevokingSession() throws Exception {
        // given
        AdminTestSession.AdminSession session = AdminTestSession.login(mockMvc, objectMapper);

        // when / then
        mockMvc.perform(post("/api/admin/auth/logout")
                        .cookie(session.cookie())
                        .header("X-CSRF-Token", "wrong-csrf-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/admin/auth/me").cookie(session.cookie()))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("만료된 관리자 세션은 CSRF 토큰이 있어도 인증할 수 없다")
    void expiredSessionIsUnauthorizedBeforeCsrfValidation() throws Exception {
        // given
        AdminTestSession.AdminSession session = AdminTestSession.login(mockMvc, objectMapper);
        byte[] tokenHash = MessageDigest.getInstance("SHA-256")
                .digest(session.cookie().getValue().getBytes(StandardCharsets.UTF_8));
        int updatedSessions = jdbcTemplate.update(
                "UPDATE admin_sessions SET expires_at = ? WHERE token_hash = ?",
                Instant.now().minusSeconds(1),
                HexFormat.of().formatHex(tokenHash)
        );
        assertThat(updatedSessions).isEqualTo(1);

        // when / then
        mockMvc.perform(post("/api/admin/auth/logout").with(session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/admin/auth/me").cookie(session.cookie()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("관리자 로그인 입력이 잘못되면 400을 반환한다")
    void loginRejectsInvalidRequest() throws Exception {
        // when / then
        mockMvc.perform(post("/api/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"invalid-email\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("잘못된 비밀번호로 로그인할 수 없다")
    void loginRejectsInvalidPassword() throws Exception {
        // given
        AdminLoginRequest request = new AdminLoginRequest("admin@example.com", "wrong-password");

        // when / then
        mockMvc.perform(post("/api/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

}
