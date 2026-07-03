package com.matstar.rating.api.dto;

public record MapRatingPinResponse(
        Long restaurantId,
        String name,
        String category,
        Double latitude,
        Double longitude
) {
}
