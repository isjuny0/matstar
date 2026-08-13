package com.matstar.rating.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Locale;

@ConfigurationProperties(prefix = "matstar.rating.review")
public record RatingReviewPolicyProperties(
        List<String> prohibitedWords
) {

    public RatingReviewPolicyProperties {
        prohibitedWords = prohibitedWords == null
                ? List.of()
                : prohibitedWords.stream()
                        .filter(StringUtils::hasText)
                        .map(String::strip)
                        .map(word -> word.toLowerCase(Locale.ROOT))
                        .distinct()
                        .toList();
    }
}
