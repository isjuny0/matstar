package com.matstar.rating.api.dto;

import java.math.BigDecimal;

public record MapRatingPinResponse(
        Long restaurantId,
        String name,
        String category,
        String address,
        String regionKey,
        Double latitude,
        Double longitude,
        long visibleRatingCount,
        boolean hasMyRating,
        long friendRatingCount,
        BigDecimal averageScore
) {
}
