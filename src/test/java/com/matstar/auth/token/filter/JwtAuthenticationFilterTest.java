package com.matstar.auth.token.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.profile.principal.ProfilePrincipal;
import com.matstar.auth.token.service.JwtTokenService;
import com.matstar.auth.token.filter.JwtAuthenticationFilter;
import com.matstar.global.config.PublicRequestMatcher;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("JWT 인증 필터")
class JwtAuthenticationFilterTest {

    @Mock
    private JwtTokenService jwtTokenService;

    @Mock
    private FilterChain filterChain;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("공개 경로는 필터가 건너뛴다")
    void filterSkipsPublicPath() throws Exception {
        // given
        JwtAuthenticationFilter filter = createFilter();
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        MockHttpServletResponse response = new MockHttpServletResponse();

        // when
        filter.doFilter(request, response, filterChain);

        // then
        verify(jwtTokenService, never()).validateAccessToken(any());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    @DisplayName("잘못된 토큰은 401로 응답한다")
    void filterWritesUnauthorizedForInvalidToken() throws Exception {
        // given
        JwtAuthenticationFilter filter = createFilter();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/restaurants/nearby");
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer access-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        when(jwtTokenService.validateAccessToken("access-token"))
                .thenThrow(new ApiException(GlobalErrorCode.UNAUTHORIZED));

        // when
        filter.doFilter(request, response, filterChain);

        // then
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("UNAUTHORIZED");
        verify(filterChain, never()).doFilter(any(), any());
    }

    @Test
    @DisplayName("유효한 토큰은 SecurityContext에 인증을 주입한다")
    void filterSetsAuthenticationForValidToken() throws Exception {
        // given
        JwtAuthenticationFilter filter = createFilter();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/restaurants/nearby");
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer access-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        ProfilePrincipal principal = new ProfilePrincipal(10L);
        when(jwtTokenService.validateAccessToken("access-token"))
                .thenReturn(principal);

        // when
        filter.doFilter(request, response, filterChain);

        // then
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal()).isEqualTo(principal);
        assertThat(SecurityContextHolder.getContext().getAuthentication().getCredentials()).isEqualTo("access-token");
        verify(filterChain).doFilter(request, response);
    }

    private JwtAuthenticationFilter createFilter() {
        return new JwtAuthenticationFilter(jwtTokenService, new ObjectMapper(), new PublicRequestMatcher(8080, 0));
    }
}
