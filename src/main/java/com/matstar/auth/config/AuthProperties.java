package com.matstar.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "matstar.auth")
public record AuthProperties(
        String jwtSecret,
        String issuer,
        Duration tokenTtl,
        Duration refreshTokenTtl,
        String appleClientId
) {
}
