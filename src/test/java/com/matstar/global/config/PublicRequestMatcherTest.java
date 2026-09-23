package com.matstar.global.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("공개 요청 경계")
class PublicRequestMatcherTest {

    @Test
    @DisplayName("Prometheus는 별도 관리 포트의 GET 요청에만 공개한다")
    void prometheusRequiresManagementPort() {
        // given
        PublicRequestMatcher matcher = new PublicRequestMatcher(8080, 9090);
        MockHttpServletRequest appRequest = request("GET", "/actuator/prometheus", 8080);
        MockHttpServletRequest managementRequest = request("GET", "/actuator/prometheus", 9090);
        MockHttpServletRequest postRequest = request("POST", "/actuator/prometheus", 9090);

        // when / then
        assertThat(matcher.matches(appRequest)).isFalse();
        assertThat(matcher.matches(managementRequest)).isTrue();
        assertThat(matcher.matches(postRequest)).isFalse();
    }

    @Test
    @DisplayName("관리 포트가 분리되지 않으면 Prometheus를 공개하지 않는다")
    void prometheusRemainsPrivateWithoutSeparatePort() {
        // given
        PublicRequestMatcher matcher = new PublicRequestMatcher(8080, 8080);
        MockHttpServletRequest request = request("GET", "/actuator/prometheus", 8080);

        // when / then
        assertThat(matcher.matches(request)).isFalse();
    }

    private MockHttpServletRequest request(String method, String path, int localPort) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setServletPath(path);
        request.setLocalPort(localPort);
        return request;
    }
}
