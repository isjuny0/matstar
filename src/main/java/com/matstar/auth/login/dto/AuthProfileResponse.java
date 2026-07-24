package com.matstar.auth.login.dto;

public record AuthProfileResponse(
        Long id,
        String nickname,
        String avatarUrl
) {
}
