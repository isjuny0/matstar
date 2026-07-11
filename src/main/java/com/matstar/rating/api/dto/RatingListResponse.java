package com.matstar.rating.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record RatingListResponse(
        Long id,
        Long profileId,
        String nickname,
        Long restaurantId,
        String restaurantName,
        String restaurantAddress,
        String restaurantCategory,
        BigDecimal score,
        String review,
        Instant visitedAt
) {
}
