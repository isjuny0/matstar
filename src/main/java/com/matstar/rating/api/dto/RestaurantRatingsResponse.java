package com.matstar.rating.api.dto;

import java.util.List;

public record RestaurantRatingsResponse(
        Long restaurantId,
        String restaurantName,
        String restaurantCategory,
        Double latitude,
        Double longitude,
        RatingListResponse myRating,
        List<RatingListResponse> friendRatings
) {
}
