package com.matstar.location.service;

import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.location.api.dto.LocationSearchResponse;
import com.matstar.location.domain.LocationSearchCandidate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class LocationSearchService {

    private static final int MAX_LIMIT = 15;

    private final KakaoLocalLocationClient kakaoLocalLocationClient;

    public List<LocationSearchResponse> search(String query, int limit) {
        validateQuery(query);
        validatePositive(limit);

        int boundedLimit = Math.min(limit, MAX_LIMIT);
        Map<String, LocationSearchCandidate> locations = new LinkedHashMap<>();

        kakaoLocalLocationClient.searchByAddress(query, boundedLimit)
                .forEach(location -> locations.putIfAbsent(buildKey(location), location));
        kakaoLocalLocationClient.searchByKeyword(query, boundedLimit)
                .forEach(location -> locations.putIfAbsent(buildKey(location), location));

        return locations.values().stream()
                .limit(boundedLimit)
                .map(location -> new LocationSearchResponse(
                        location.name(),
                        location.category(),
                        location.address(),
                        location.latitude(),
                        location.longitude()
                ))
                .toList();
    }

    private void validateQuery(String query) {
        if (!StringUtils.hasText(query)) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }

    private void validatePositive(int value) {
        if (value < 1) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }

    private String buildKey(LocationSearchCandidate location) {
        return location.name() + "|" + location.address() + "|" + location.latitude() + "|" + location.longitude();
    }
}
