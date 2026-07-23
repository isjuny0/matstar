package com.matstar.restaurant.support;

import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.List;

public final class RestaurantCategoryNormalizer {

    private static final String FOOD_PREFIX = "음식점";

    private RestaurantCategoryNormalizer() {
    }

    public static String normalizeDisplayCategory(String category) {
        List<String> categories = split(category);
        if (categories.isEmpty()) {
            return null;
        }
        if (FOOD_PREFIX.equals(categories.get(0)) && categories.size() == 1) {
            return null;
        }
        if (FOOD_PREFIX.equals(categories.get(0)) && categories.size() > 1) {
            categories = categories.subList(1, categories.size());
        }
        return String.join(" > ", categories);
    }

    public static String normalizeCategoryKey(String category) {
        List<String> categories = split(category);
        if (categories.isEmpty()) {
            return null;
        }
        if (FOOD_PREFIX.equals(categories.get(0)) && categories.size() > 1) {
            return categories.get(1);
        }
        if (FOOD_PREFIX.equals(categories.get(0))) {
            return null;
        }
        return categories.get(0);
    }

    private static List<String> split(String category) {
        if (!StringUtils.hasText(category)) {
            return List.of();
        }
        return Arrays.stream(category.split(">"))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .toList();
    }
}
