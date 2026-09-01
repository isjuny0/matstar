package com.matstar.location.api.dto;

import com.matstar.location.domain.LocationSearchGroup;
import com.matstar.location.domain.LocationSearchType;

public record LocationSearchResponse(
        LocationSearchGroup group,
        LocationSearchType type,
        String name,
        String subtitle,
        Double latitude,
        Double longitude,
        Long distanceMeters
) {
}
