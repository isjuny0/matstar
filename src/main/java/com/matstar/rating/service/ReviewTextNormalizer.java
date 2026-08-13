package com.matstar.rating.service;

import java.util.Locale;
import java.util.regex.Pattern;

final class ReviewTextNormalizer {

    private static final Pattern WHITESPACE = Pattern.compile("[\\s\\p{Z}]+", Pattern.UNICODE_CHARACTER_CLASS);

    private ReviewTextNormalizer() {
    }

    static String normalizeWhitespace(String text) {
        if (text == null) {
            return null;
        }
        String normalized = WHITESPACE.matcher(text).replaceAll(" ").strip();
        return normalized.isBlank() ? null : normalized;
    }

    static String normalizeForComparison(String text) {
        String normalized = normalizeWhitespace(text);
        return normalized == null ? null : normalized.toLowerCase(Locale.ROOT);
    }
}
