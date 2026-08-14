package com.matstar.auth.admin.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.admin.api.AdminAuthController;
import com.matstar.auth.admin.service.AdminSessionService;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.exception.GlobalErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class AdminCsrfFilter extends OncePerRequestFilter {

    private static final String CSRF_TOKEN_HEADER = "X-CSRF-Token";
    private static final RequestMatcher ADMIN_REQUEST_MATCHER = new AntPathRequestMatcher("/api/admin/**");
    private static final RequestMatcher LOGIN_REQUEST_MATCHER = new AntPathRequestMatcher("/api/admin/auth/login", HttpMethod.POST.name());
    private static final Set<String> UNSAFE_METHODS = Set.of(HttpMethod.POST.name(), HttpMethod.PUT.name(), HttpMethod.PATCH.name(), HttpMethod.DELETE.name());

    private final AdminSessionService adminSessionService;
    private final ObjectMapper objectMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !ADMIN_REQUEST_MATCHER.matches(request)
                || LOGIN_REQUEST_MATCHER.matches(request)
                || !UNSAFE_METHODS.contains(request.getMethod());
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (!adminSessionService.isCsrfTokenValid(extractSessionToken(request), request.getHeader(CSRF_TOKEN_HEADER))) {
            writeForbiddenResponse(response);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private String extractSessionToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (AdminAuthController.SESSION_COOKIE_NAME.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private void writeForbiddenResponse(HttpServletResponse response) throws IOException {
        response.setStatus(GlobalErrorCode.FORBIDDEN.getHttpStatus().value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(
                ResponseDto.ofFailure(GlobalErrorCode.FORBIDDEN.getErrorCode(), GlobalErrorCode.FORBIDDEN.getMessage())
        ));
    }
}
