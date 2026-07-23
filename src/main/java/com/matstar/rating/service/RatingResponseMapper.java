package com.matstar.rating.service;

import com.matstar.rating.api.dto.MapRatingPinResponse;
import com.matstar.rating.api.dto.RatingListResponse;
import com.matstar.rating.api.dto.RatingResponse;
import com.matstar.rating.entity.RatingEntity;
import com.matstar.rating.repository.MapRatingPinView;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Component
public class RatingResponseMapper {

    public RatingResponse toRatingResponse(RatingEntity rating) {
        return new RatingResponse(
                rating.getId(),
                rating.getRestaurant().getId(),
                rating.getScore(),
                rating.getReview(),
                rating.getVisitedAt()
        );
    }

    public RatingListResponse toRatingListResponse(RatingEntity rating) {
        return new RatingListResponse(
                rating.getId(),
                rating.getProfile().getId(),
                rating.getProfile().getNickname(),
                rating.getRestaurant().getId(),
                rating.getRestaurant().getName(),
                rating.getRestaurant().getAddress(),
                rating.getRestaurant().getCategory(),
                rating.getScore(),
                rating.getReview(),
                rating.getVisitedAt()
        );
    }

    public MapRatingPinResponse toMapRatingPinResponse(MapRatingPinView pinView) {
        long visibleRatingCount = pinView.getVisibleRatingCount() == null ? 0L : pinView.getVisibleRatingCount();
        long myRatingCount = pinView.getMyRatingCount() == null ? 0L : pinView.getMyRatingCount();
        BigDecimal averageScore = pinView.getAverageScore() == null
                ? null
                : BigDecimal.valueOf(pinView.getAverageScore()).setScale(1, RoundingMode.HALF_UP);
        String address = normalizeAddress(pinView.getAddress());
        String cadastralAddress = normalizeAddress(pinView.getCadastralAddress());

        return new MapRatingPinResponse(
                pinView.getRestaurantId(),
                pinView.getName(),
                pinView.getCategory(),
                address,
                resolveRegionKey(firstNonBlank(cadastralAddress, address)),
                pinView.getLatitude(),
                pinView.getLongitude(),
                visibleRatingCount,
                myRatingCount > 0,
                visibleRatingCount - myRatingCount,
                averageScore
        );
    }

    private String normalizeAddress(String address) {
        if (!StringUtils.hasText(address)) {
            return null;
        }
        return address.trim();
    }

    private String firstNonBlank(String first, String second) {
        if (StringUtils.hasText(first)) {
            return first;
        }
        return second;
    }

    private String resolveRegionKey(String address) {
        if (!StringUtils.hasText(address)) {
            return null;
        }

        String[] parts = address.trim().split("\\s+");
        if (parts.length == 0) {
            return null;
        }

        List<String> regionParts = new ArrayList<>();

        String province = resolveProvince(parts[0]);
        if (province != null) {
            regionParts.add(province);
        } else if (isAdministrativeUnit(parts[0])) {
            regionParts.add(parts[0]);
        }

        String district = findFirstMatchingPart(parts, 1, part -> part.endsWith("시") || part.endsWith("군") || part.endsWith("구"));
        if (district != null) {
            regionParts.add(district);
        }

        String neighborhood = findFirstMatchingPart(parts, 2, part -> part.endsWith("읍") || part.endsWith("면") || part.endsWith("동") || part.endsWith("리"));
        if (neighborhood != null) {
            regionParts.add(neighborhood);
        }

        if (regionParts.isEmpty()) {
            return null;
        }
        return String.join(" > ", regionParts);
    }

    private String resolveProvince(String value) {
        return switch (value) {
            case "서울" -> "서울특별시";
            case "부산" -> "부산광역시";
            case "대구" -> "대구광역시";
            case "인천" -> "인천광역시";
            case "광주" -> "광주광역시";
            case "대전" -> "대전광역시";
            case "울산" -> "울산광역시";
            case "세종" -> "세종특별자치시";
            case "경기" -> "경기도";
            case "강원" -> "강원도";
            case "충북" -> "충청북도";
            case "충남" -> "충청남도";
            case "전북" -> "전북특별자치도";
            case "전남" -> "전라남도";
            case "경북" -> "경상북도";
            case "경남" -> "경상남도";
            case "제주" -> "제주특별자치도";
            default -> isAdministrativeUnit(value) ? value : null;
        };
    }

    private boolean isAdministrativeUnit(String value) {
        return value.endsWith("특별시")
                || value.endsWith("광역시")
                || value.endsWith("특별자치시")
                || value.endsWith("도");
    }

    private String findFirstMatchingPart(String[] parts, int startIndex, java.util.function.Predicate<String> predicate) {
        for (int i = startIndex; i < parts.length; i++) {
            if (predicate.test(parts[i])) {
                return parts[i];
            }
        }
        return null;
    }
}
