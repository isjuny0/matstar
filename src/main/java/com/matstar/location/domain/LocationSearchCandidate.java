package com.matstar.location.domain;

public record LocationSearchCandidate(
        LocationSearchType type,
        String name,
        String subtitle,
        Double latitude,
        Double longitude
) {
}
