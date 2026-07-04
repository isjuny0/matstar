package com.matstar.rating.api.dto;

import java.util.List;

public record MapRatingPageResponse(
        List<MapRatingPinResponse> items,
        Long nextCursor,
        boolean hasNext
) {
}
