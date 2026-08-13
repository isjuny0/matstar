package com.matstar.rating.service;

import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.repository.ProhibitedWordRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RatingReviewPolicy {

    private static final int MAX_REVIEW_LENGTH = 100;

    private final ProhibitedWordRepository prohibitedWordRepository;

    public String normalizeAndValidate(String review) {
        String normalizedReview = ReviewTextNormalizer.normalizeWhitespace(review);
        if (normalizedReview == null) {
            return null;
        }
        if (normalizedReview.length() > MAX_REVIEW_LENGTH) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
        validateProhibitedWords(normalizedReview);
        return normalizedReview;
    }

    private void validateProhibitedWords(String review) {
        String normalizedReview = ReviewTextNormalizer.normalizeForComparison(review);
        boolean containsProhibitedWord = prohibitedWordRepository.findActiveNormalizedWords().stream()
                .anyMatch(normalizedReview::contains);
        if (containsProhibitedWord) {
            throw new ApiException(GlobalErrorCode.PROHIBITED_REVIEW);
        }
    }
}
