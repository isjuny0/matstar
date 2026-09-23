package com.matstar.global.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;

@Component
public class PublicRequestMatcher implements RequestMatcher {

    private static final RequestMatcher PUBLIC_ENDPOINTS = new OrRequestMatcher(
            new AntPathRequestMatcher("/api/health", HttpMethod.GET.name()),
            new AntPathRequestMatcher("/api/auth/**"),
            new AntPathRequestMatcher("/api/admin/auth/login", HttpMethod.POST.name()),
            new AntPathRequestMatcher("/admin/**"),
            new AntPathRequestMatcher("/actuator/health"),
            new AntPathRequestMatcher("/actuator/info")
    );
    private static final RequestMatcher PROMETHEUS_ENDPOINT =
            new AntPathRequestMatcher("/actuator/prometheus", HttpMethod.GET.name());

    private final int appPort;
    private final int managementPort;

    public PublicRequestMatcher(
            @Value("${server.port:8080}") int appPort,
            @Value("${management.server.port:0}") int managementPort
    ) {
        this.appPort = appPort;
        this.managementPort = managementPort;
    }

    @Override
    public boolean matches(HttpServletRequest request) {
        if (PUBLIC_ENDPOINTS.matches(request)) {
            return true;
        }

        // 메트릭은 별도 관리 포트에서만 익명 수집을 허용한다.
        return managementPort > 0
                && managementPort != appPort
                && request.getLocalPort() == managementPort
                && PROMETHEUS_ENDPOINT.matches(request);
    }
}
