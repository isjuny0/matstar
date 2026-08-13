package com.matstar.rating.api.dto;

public record ProhibitedWordUpdateRequest(
        String word,
        Boolean active
) {
}
