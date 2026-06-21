package com.matstar.auth.domain;

public record AuthenticatedProfile(
        Long profileId,
        String provider,
        String nickname
) {
}
