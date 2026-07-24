package com.matstar.auth.domain;

public record SocialPrincipal(
        String subject,
        String nickname,
        String avatarUrl
) {
}
