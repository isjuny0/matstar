package com.matstar.feed.api.dto;

public record RatingFeedRestaurantResponse(
        Long id,
        String name,
        String category,
        Double latitude,
        Double longitude
) {
}
