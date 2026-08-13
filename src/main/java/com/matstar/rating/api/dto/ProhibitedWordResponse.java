package com.matstar.rating.api.dto;

import java.time.Instant;

public record ProhibitedWordResponse(
        Long id,
        String word,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
