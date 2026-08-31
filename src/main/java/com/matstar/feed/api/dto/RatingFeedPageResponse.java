package com.matstar.feed.api.dto;

import java.util.List;

public record RatingFeedPageResponse(
        List<RatingFeedResponse> items,
        String nextCursor,
        boolean hasNext
) {
}
