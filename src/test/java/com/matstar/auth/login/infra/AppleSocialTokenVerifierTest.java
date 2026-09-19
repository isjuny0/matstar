package com.matstar.auth.login.infra;

import com.matstar.auth.login.domain.SocialPrincipal;
import com.matstar.auth.token.config.AuthProperties;
import com.matstar.global.exception.ApiException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Apple ID 토큰 검증기")
class AppleSocialTokenVerifierTest {

    @Test
    @DisplayName("검증된 Apple ID 토큰의 subject를 반환한다")
    void verifyReturnsAppleSubject() {
        // given
        JwtDecoder jwtDecoder = mock(JwtDecoder.class);
        Jwt jwt = Jwt.withTokenValue("apple-token")
                .header("alg", "RS256")
                .subject("apple-subject")
                .audience(List.of("com.matstar.Matstar"))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        when(jwtDecoder.decode("apple-token")).thenReturn(jwt);
        AppleSocialTokenVerifier verifier = new AppleSocialTokenVerifier(authProperties(), jwtDecoder);

        // when
        SocialPrincipal principal = verifier.verify("apple-token");

        // then
        assertThat(principal.subject()).isEqualTo("apple-subject");
        assertThat(principal.nickname()).isNull();
        assertThat(principal.avatarUrl()).isNull();
    }

    @Test
    @DisplayName("검증에 실패한 Apple ID 토큰은 거부한다")
    void verifyRejectsInvalidIdentityToken() {
        // given
        JwtDecoder jwtDecoder = mock(JwtDecoder.class);
        when(jwtDecoder.decode("invalid-token")).thenThrow(new JwtException("invalid token"));
        AppleSocialTokenVerifier verifier = new AppleSocialTokenVerifier(authProperties(), jwtDecoder);

        // when / then
        assertThatThrownBy(() -> verifier.verify("invalid-token"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getErrorCode().getErrorCode()).isEqualTo("UNAUTHORIZED"));
    }

    private AuthProperties authProperties() {
        return new AuthProperties(
                "secret",
                "matstar",
                Duration.ofHours(1),
                Duration.ofDays(30),
                "com.matstar.Matstar",
                null,
                null,
                null,
                null
        );
    }
}
