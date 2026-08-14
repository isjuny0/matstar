package com.matstar.auth.admin.api;

import com.matstar.auth.admin.api.dto.AdminLoginRequest;
import com.matstar.auth.admin.api.dto.AdminSessionResponse;
import com.matstar.auth.admin.domain.AdminPrincipal;
import com.matstar.auth.admin.service.AdminSessionService;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@RestController
@RequestMapping("/api/admin/auth")
@RequiredArgsConstructor
public class AdminAuthController {

    public static final String SESSION_COOKIE_NAME = "MATSTAR_ADMIN_SESSION";

    private final AdminSessionService adminSessionService;

    @PostMapping("/login")
    public ResponseDto<AdminSessionResponse> login(
            @Valid @RequestBody AdminLoginRequest request,
            HttpServletResponse response
    ) {
        AdminSessionService.AdminSession session = adminSessionService.login(request.email(), request.password());
        response.addHeader("Set-Cookie", createSessionCookie(session.token(), session.expiresAt()).toString());
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                new AdminSessionResponse(session.principal().adminUserId(), session.principal().email(), session.expiresAt(), session.csrfToken())
        );
    }

    @PostMapping("/logout")
    public ResponseDto<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        adminSessionService.logout(extractSessionToken(request));
        response.addHeader("Set-Cookie", deleteSessionCookie().toString());
        return ResponseDto.ofSuccess(SuccessMessage.OPERATION_SUCCESS);
    }

    @GetMapping("/me")
    public ResponseDto<AdminSessionResponse> getCurrentAdmin(@AuthenticationPrincipal AdminPrincipal principal) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                new AdminSessionResponse(principal.adminUserId(), principal.email(), null, null)
        );
    }

    private String extractSessionToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (SESSION_COOKIE_NAME.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private ResponseCookie createSessionCookie(String token, java.time.Instant expiresAt) {
        return ResponseCookie.from(SESSION_COOKIE_NAME, token)
                .httpOnly(true)
                .secure(true)
                .sameSite("Strict")
                .path("/api/admin")
                .maxAge(Duration.between(java.time.Instant.now(), expiresAt))
                .build();
    }

    private ResponseCookie deleteSessionCookie() {
        return ResponseCookie.from(SESSION_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(true)
                .sameSite("Strict")
                .path("/api/admin")
                .maxAge(Duration.ZERO)
                .build();
    }
}
