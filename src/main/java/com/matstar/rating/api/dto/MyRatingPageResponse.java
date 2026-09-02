package com.matstar.rating.api.dto;

import java.math.BigDecimal;
import java.util.List;

public record MyRatingPageResponse(
        List<MyRatingResponse> content,
        String nextCursor,
        boolean hasNext,
        long totalCount,
        BigDecimal averageScore
) {
}
