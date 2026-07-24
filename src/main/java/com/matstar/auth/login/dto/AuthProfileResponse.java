package com.matstar.auth.api.dto;

public record AuthProfileResponse(
        Long id,
        String nickname,
        String avatarUrl
) {
}
