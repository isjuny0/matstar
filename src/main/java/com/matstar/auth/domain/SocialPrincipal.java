package com.matstar.auth.domain;

public record SocialPrincipal(
        String subject,
        String email,
        String nickname,
        String avatarUrl
) {
}
