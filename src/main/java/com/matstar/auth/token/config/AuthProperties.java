package com.matstar.auth.token.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "matstar.auth")
public record AuthProperties(
        String jwtSecret,
        String issuer,
        Duration tokenTtl,
        Duration refreshTokenTtl,
        String appleClientId,
        String appleTeamId,
        String appleKeyId,
        String applePrivateKey,
        String appleTokenEncryptionKey
) {
}
