package com.matstar.feed.api.dto;

public record FriendRatingFeedRestaurantResponse(
        Long id,
        String name,
        String category,
        Double latitude,
        Double longitude
) {
}
