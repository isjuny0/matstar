package com.matstar.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.admin.api.AdminAuthController;
import com.matstar.auth.admin.api.dto.AdminLoginRequest;
import jakarta.servlet.http.Cookie;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public final class AdminTestSession {

    private AdminTestSession() {
    }

    public static Cookie login(MockMvc mockMvc, ObjectMapper objectMapper) throws Exception {
        return mockMvc.perform(post("/api/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AdminLoginRequest("admin@example.com", "test-admin-password"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getCookie(AdminAuthController.SESSION_COOKIE_NAME);
    }
}
