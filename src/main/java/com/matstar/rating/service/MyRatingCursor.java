package com.matstar.rating.service;

import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;

import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.Base64;

record MyRatingCursor(Instant visitedAt, Long ratingId) {

    String encode() {
        String value = visitedAt.getEpochSecond() + ":" + visitedAt.getNano() + ":" + ratingId;
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    static MyRatingCursor decode(String cursor) {
        try {
            String value = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = value.split(":", -1);
            if (parts.length != 3) {
                throw new IllegalArgumentException();
            }

            Instant visitedAt = Instant.ofEpochSecond(Long.parseLong(parts[0]), Integer.parseInt(parts[1]));
            Long ratingId = Long.parseLong(parts[2]);
            if (ratingId <= 0) {
                throw new IllegalArgumentException();
            }
            return new MyRatingCursor(visitedAt, ratingId);
        } catch (IllegalArgumentException | DateTimeException ex) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }
}
