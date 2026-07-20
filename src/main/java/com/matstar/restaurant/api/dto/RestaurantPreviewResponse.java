package com.matstar.restaurant.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record RestaurantPreviewResponse(
        String provider,
        String providerPlaceId,
        String name,
        String category,
        String address,
        String cadastralAddress,
        Double latitude,
        Double longitude,
        Long distanceMeters
) {
}
