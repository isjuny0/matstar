package com.matstar.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.admin.api.AdminAuthController;
import com.matstar.auth.admin.api.dto.AdminLoginRequest;
import jakarta.servlet.http.Cookie;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.fasterxml.jackson.databind.JsonNode;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public final class AdminTestSession {

    private AdminTestSession() {
    }

    public static AdminSession login(MockMvc mockMvc, ObjectMapper objectMapper) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AdminLoginRequest("admin@example.com", "test-admin-password"))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode content = objectMapper.readTree(result.getResponse().getContentAsString()).path("content");
        Cookie cookie = result.getResponse().getCookie(AdminAuthController.SESSION_COOKIE_NAME);
        return new AdminSession(cookie, content.path("csrfToken").asText());
    }

    public record AdminSession(Cookie cookie, String csrfToken) implements RequestPostProcessor {

        @Override
        public MockHttpServletRequest postProcessRequest(MockHttpServletRequest request) {
            request.setCookies(cookie);
            request.addHeader("X-CSRF-Token", csrfToken);
            return request;
        }
    }
}
