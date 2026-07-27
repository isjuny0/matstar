package com.matstar.auth.login.domain;

public record SocialPrincipal(
        String subject,
        String nickname,
        String avatarUrl
) {
}
