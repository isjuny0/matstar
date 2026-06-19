package com.matstar.restaurant.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record RestaurantResponse(
        Long id,
        String provider,
        String name,
        String category,
        String address,
        Double latitude,
        Double longitude,
        Long distanceMeters
) {
}
