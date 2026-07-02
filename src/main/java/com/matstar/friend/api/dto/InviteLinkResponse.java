package com.matstar.friend.api.dto;

import java.time.Instant;

public record InviteLinkResponse(
        String token,
        Instant expiresAt,
        int maxUses,
        int useCount
) {
}
