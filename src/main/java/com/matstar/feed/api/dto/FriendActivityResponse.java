package com.matstar.feed.api.dto;

import com.matstar.feed.domain.FriendActivityType;

import java.math.BigDecimal;
import java.time.Instant;

public record FriendActivityResponse(
        Long activityId,
        FriendActivityType type,
        FriendActivityProfileResponse actor,
        FriendActivityRestaurantResponse restaurant,
        BigDecimal score,
        String review,
        Instant createdAt
) {
}
