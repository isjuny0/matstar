package com.matstar.auth.token.dto;

import java.time.Instant;

public record TokenRefreshResponse(
        String accessToken,
        Instant expiresAt,
        String refreshToken
) {
}
