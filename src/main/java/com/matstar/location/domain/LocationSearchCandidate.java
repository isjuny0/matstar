package com.matstar.location.domain;

public record LocationSearchCandidate(
        String name,
        String category,
        String address,
        Double latitude,
        Double longitude
) {
}
