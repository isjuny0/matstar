package com.matstar.global.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.admin.filter.AdminCsrfFilter;
import com.matstar.auth.admin.filter.AdminSessionFilter;
import com.matstar.auth.token.filter.JwtAuthenticationFilter;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.exception.GlobalErrorCode;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Configuration
public class SecurityConfig {

    private static final RequestMatcher PUBLIC_REQUEST_MATCHER = new OrRequestMatcher(
            new AntPathRequestMatcher("/api/health", HttpMethod.GET.name()),
            new AntPathRequestMatcher("/api/auth/**"),
            new AntPathRequestMatcher("/api/admin/auth/login", HttpMethod.POST.name()),
            new AntPathRequestMatcher("/admin/**"),
            new AntPathRequestMatcher("/actuator/health"),
            new AntPathRequestMatcher("/actuator/info")
    );

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            AdminCsrfFilter adminCsrfFilter,
            AdminSessionFilter adminSessionFilter,
            JwtAuthenticationFilter jwtAuthenticationFilter,
            ObjectMapper objectMapper
    ) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint((request, response, authException) ->
                                writeErrorResponse(response, objectMapper, GlobalErrorCode.UNAUTHORIZED))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                writeErrorResponse(response, objectMapper, GlobalErrorCode.FORBIDDEN))
                )
                .addFilterBefore(adminSessionFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(adminCsrfFilter, AdminSessionFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_REQUEST_MATCHER).permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated()
                )
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    public static boolean isPublicRequest(HttpServletRequest request) {
        return PUBLIC_REQUEST_MATCHER.matches(request);
    }

    private void writeErrorResponse(
            HttpServletResponse response,
            ObjectMapper objectMapper,
            GlobalErrorCode errorCode
    ) throws IOException {
        response.setStatus(errorCode.getHttpStatus().value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(
                ResponseDto.ofFailure(errorCode.getErrorCode(), errorCode.getMessage())
        ));
    }
}
