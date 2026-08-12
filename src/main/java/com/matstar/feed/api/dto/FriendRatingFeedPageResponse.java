package com.matstar.feed.api.dto;

import java.util.List;

public record FriendRatingFeedPageResponse(
        List<FriendRatingFeedResponse> items,
        Long nextCursor,
        boolean hasNext
) {
}
