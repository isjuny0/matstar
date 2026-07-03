package com.matstar.rating.api.dto;

import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;

import java.util.Locale;

public enum MapRatingScope {
    ALL,
    MINE,
    FRIENDS;

    public static MapRatingScope from(String value) {
        if (value == null || value.isBlank()) {
            return ALL;
        }

        try {
            return MapRatingScope.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }
}
