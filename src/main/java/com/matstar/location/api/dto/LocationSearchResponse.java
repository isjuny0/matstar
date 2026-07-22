package com.matstar.location.api.dto;

public record LocationSearchResponse(
        String name,
        Double latitude,
        Double longitude,
        Long distanceMeters
) {
}
