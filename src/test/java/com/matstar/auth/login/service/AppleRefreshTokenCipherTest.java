package com.matstar.auth.login.service;

import com.matstar.auth.token.config.AuthProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Apple refresh token 암호화기")
class AppleRefreshTokenCipherTest {

    @Test
    @DisplayName("Apple refresh token을 암호화한 뒤 원래 값으로 복호화한다")
    void encryptThenDecryptReturnsOriginalToken() {
        // given
        AppleRefreshTokenCipher cipher = new AppleRefreshTokenCipher(authProperties());

        // when
        String encrypted = cipher.encrypt("apple-refresh-token");
        String decrypted = cipher.decrypt(encrypted);

        // then
        assertThat(encrypted).isNotEqualTo("apple-refresh-token");
        assertThat(decrypted).isEqualTo("apple-refresh-token");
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
                "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
        );
    }
}
