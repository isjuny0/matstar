package com.matstar.restaurant.api.dto;

import java.util.List;

public record RestaurantSavePageResponse(
        List<RestaurantSaveResponse> items,
        Long nextCursor,
        boolean hasNext
) {
}
