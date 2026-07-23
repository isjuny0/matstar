package com.matstar.rating.api.dto;

import java.math.BigDecimal;

public record MapRatingPinResponse(
        Long restaurantId,
        String name,
        String category,
        String regionKey,
        Double latitude,
        Double longitude,
        BigDecimal averageScore
) {
}
