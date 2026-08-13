package com.matstar.rating.service;

import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.config.RatingReviewPolicyProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Locale;
import java.util.regex.Pattern;

@Component
@RequiredArgsConstructor
public class RatingReviewPolicy {

    private static final int MAX_REVIEW_LENGTH = 100;
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private final RatingReviewPolicyProperties properties;

    public String normalizeAndValidate(String review) {
        if (!StringUtils.hasText(review)) {
            return null;
        }

        String normalizedReview = WHITESPACE.matcher(review.strip()).replaceAll(" ");
        if (normalizedReview.length() > MAX_REVIEW_LENGTH) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
        validateProhibitedWords(normalizedReview);
        return normalizedReview;
    }

    private void validateProhibitedWords(String review) {
        String normalizedLowerCaseReview = review.toLowerCase(Locale.ROOT);
        boolean containsProhibitedWord = properties.prohibitedWords().stream()
                .anyMatch(normalizedLowerCaseReview::contains);
        if (containsProhibitedWord) {
            throw new ApiException(GlobalErrorCode.PROHIBITED_REVIEW);
        }
    }
}
