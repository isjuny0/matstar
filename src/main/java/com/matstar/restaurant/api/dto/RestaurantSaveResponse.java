package com.matstar.restaurant.api.dto;

import java.time.Instant;

public record RestaurantSaveResponse(
        Long restaurantId,
        String name,
        String category,
        String address,
        Double latitude,
        Double longitude,
        Instant savedAt
) {
}
