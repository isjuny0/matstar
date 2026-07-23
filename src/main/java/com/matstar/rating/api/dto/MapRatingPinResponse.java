package com.matstar.rating.api.dto;

import java.math.BigDecimal;

public record MapRatingPinResponse(
        Long restaurantId,
        Double latitude,
        Double longitude,
        BigDecimal averageScore
) {
}
