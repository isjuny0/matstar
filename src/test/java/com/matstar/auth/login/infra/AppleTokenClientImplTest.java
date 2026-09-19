package com.matstar.auth.login.infra;

import com.matstar.auth.token.config.AuthProperties;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;

@DisplayName("Apple 토큰 클라이언트")
class AppleTokenClientImplTest {

    @Test
    @DisplayName("Apple 토큰 교환 서버 오류는 내부 오류로 처리한다")
    void exchangeAuthorizationCodeReturnsInternalServerErrorWhenAppleServerFails() throws Exception {
        // given
        RestClient.Builder builder = RestClient.builder().baseUrl("https://appleid.apple.com");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        AppleTokenClientImpl client = new AppleTokenClientImpl(authProperties(), builder.build());
        server.expect(requestTo("https://appleid.apple.com/auth/token"))
                .andRespond(withServerError());

        // when / then
        assertThatThrownBy(() -> client.exchangeAuthorizationCode("apple-code"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getErrorCode())
                        .isEqualTo(GlobalErrorCode.INTERNAL_SERVER_ERROR));
        server.verify();
    }

    private AuthProperties authProperties() throws Exception {
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("EC");
        keyPairGenerator.initialize(new ECGenParameterSpec("secp256r1"));
        String privateKey = Base64.getEncoder().encodeToString(keyPairGenerator.generateKeyPair().getPrivate().getEncoded());

        return new AuthProperties(
                "secret",
                "matstar",
                Duration.ofHours(1),
                Duration.ofDays(30),
                "com.matstar.Matstar",
                "team-id",
                "key-id",
                privateKey,
                "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
        );
    }
}
