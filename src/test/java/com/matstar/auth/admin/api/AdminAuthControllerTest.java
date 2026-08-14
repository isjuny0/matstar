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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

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
                .andReturn()
                .getResponse()
                .getCookie(AdminAuthController.SESSION_COOKIE_NAME);

        mockMvc.perform(get("/api/admin/auth/me").cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.email").value("admin@example.com"));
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

    private Cookie login() throws Exception {
        return mockMvc.perform(post("/api/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AdminLoginRequest("admin@example.com", "test-admin-password"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getCookie(AdminAuthController.SESSION_COOKIE_NAME);
    }
}
