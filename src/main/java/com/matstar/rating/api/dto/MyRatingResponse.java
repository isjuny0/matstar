package com.matstar.rating.api.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record MyRatingResponse(
        Long ratingId,
        Long restaurantId,
        String restaurantName,
        String restaurantCategory,
        BigDecimal score,
        String review,
        LocalDate visitedAt
) {
}
