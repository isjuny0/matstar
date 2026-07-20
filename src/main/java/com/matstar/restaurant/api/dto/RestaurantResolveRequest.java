package com.matstar.restaurant.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RestaurantResolveRequest(
        @NotBlank @Size(max = 30) String provider,
        @NotBlank @Size(max = 100) String providerPlaceId,
        @NotBlank @Size(max = 150) String name,
        @Size(max = 80) String category,
        @Size(max = 300) String address,
        @Size(max = 300) String cadastralAddress,
        @NotNull Double latitude,
        @NotNull Double longitude
) {
}
