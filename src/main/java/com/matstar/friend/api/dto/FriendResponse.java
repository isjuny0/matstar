package com.matstar.friend.api.dto;

public record FriendResponse(
        Long id,
        String nickname,
        String avatarUrl
) {
}
