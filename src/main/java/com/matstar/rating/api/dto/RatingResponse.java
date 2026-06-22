package com.matstar.rating.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record RatingResponse(
        Long id,
        Long restaurantId,
        BigDecimal score,
        String review,
        Instant visitedAt
) {
}
