package com.matstar.feed.api.dto;

public record FriendActivityRestaurantResponse(
        Long id,
        String name,
        String category,
        Double latitude,
        Double longitude
) {
}
