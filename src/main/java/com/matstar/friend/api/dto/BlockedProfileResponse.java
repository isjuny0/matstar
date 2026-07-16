package com.matstar.friend.api.dto;

public record BlockedProfileResponse(
        Long id,
        String nickname,
        String avatarUrl
) {
}
