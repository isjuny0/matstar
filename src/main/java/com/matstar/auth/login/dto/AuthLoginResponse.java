package com.matstar.auth.login.dto;

import java.time.Instant;

public record AuthLoginResponse(
        String accessToken,
        String tokenType,
        Instant expiresAt,
        boolean createdProfile,
        AuthProfileResponse profile,
        String refreshToken
) {
}
