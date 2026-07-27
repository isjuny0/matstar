package com.matstar.auth.admin.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.admin.config.AdminProperties;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.exception.GlobalErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Component
@RequiredArgsConstructor
public class AdminTokenFilter extends OncePerRequestFilter {

    private static final String ADMIN_TOKEN_HEADER = "X-Admin-Token";
    private static final RequestMatcher ADMIN_REQUEST_MATCHER = new AntPathRequestMatcher("/api/admin/**");

    private final AdminProperties adminProperties;
    private final ObjectMapper objectMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !ADMIN_REQUEST_MATCHER.matches(request);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String adminToken = request.getHeader(ADMIN_TOKEN_HEADER);
        if (!StringUtils.hasText(adminToken) || !adminProperties.token().equals(adminToken)) {
            SecurityContextHolder.clearContext();
            writeErrorResponse(response);
            return;
        }

        var authentication = new UsernamePasswordAuthenticationToken("admin", adminToken, List.of());
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);
        filterChain.doFilter(request, response);
    }

    private void writeErrorResponse(HttpServletResponse response) throws IOException {
        response.setStatus(GlobalErrorCode.UNAUTHORIZED.getHttpStatus().value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(
                ResponseDto.ofFailure(
                        GlobalErrorCode.UNAUTHORIZED.getErrorCode(),
                        GlobalErrorCode.UNAUTHORIZED.getMessage()
                )
        ));
    }
}
