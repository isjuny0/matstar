package com.matstar.rating.api.dto;

import java.math.BigDecimal;

public record MapRatingPinResponse(
        Long restaurantId,
        String category,
        String regionKey,
        Double latitude,
        Double longitude,
        BigDecimal averageScore
) {
}
