package com.matstar.rating.api.dto;

import jakarta.validation.constraints.NotNull;

public record ProhibitedWordCreateRequest(
        @NotNull String word
) {
}
