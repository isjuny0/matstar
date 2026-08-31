package com.matstar.feed.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record RatingFeedResponse(
        Long id,
        boolean isMine,
        RatingFeedActorResponse actor,
        RatingFeedRestaurantResponse restaurant,
        BigDecimal score,
        String review,
        LocalDate visitedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
