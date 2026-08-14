package com.matstar.auth.admin.api.dto;

import java.time.Instant;

public record AdminSessionResponse(
        Long adminUserId,
        String email,
        Instant expiresAt,
        String csrfToken
) {
}
