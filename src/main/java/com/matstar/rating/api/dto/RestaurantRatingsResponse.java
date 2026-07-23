package com.matstar.rating.api.dto;

import java.util.List;

public record RestaurantRatingsResponse(
        Long restaurantId,
        String restaurantName,
        String restaurantCategory,
        RatingListResponse myRating,
        List<RatingListResponse> friendRatings
) {
}
