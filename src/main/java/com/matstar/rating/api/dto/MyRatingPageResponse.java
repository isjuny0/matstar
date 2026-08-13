package com.matstar.rating.api.dto;

import java.util.List;

public record MyRatingPageResponse(
        List<MyRatingResponse> content,
        String nextCursor,
        boolean hasNext
) {
}
