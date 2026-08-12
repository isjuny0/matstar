package com.matstar.feed.api.dto;

import java.util.List;

public record FriendActivityPageResponse(
        List<FriendActivityResponse> items,
        Long nextCursor,
        boolean hasNext
) {
}
