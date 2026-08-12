package com.matstar.feed.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record FriendRatingFeedResponse(
        Long ratingId,
        FriendRatingFeedProfileResponse actor,
        FriendRatingFeedRestaurantResponse restaurant,
        BigDecimal score,
        String review,
        Instant createdAt
) {
}
