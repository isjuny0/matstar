package com.matstar.location.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record LocationSearchResponse(
        String name,
        String category,
        String address,
        Double latitude,
        Double longitude
) {
}
