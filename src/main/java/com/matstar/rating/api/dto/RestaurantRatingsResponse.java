package com.matstar.rating.api.dto;

import java.util.List;

public record RestaurantRatingsResponse(
        RatingListResponse myRating,
        List<RatingListResponse> friendRatings
) {
}
