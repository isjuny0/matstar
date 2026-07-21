package com.matstar.location.service;

import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.location.api.dto.LocationSearchResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class LocationSearchService {

    private static final int MAX_LIMIT = 15;

    private final KakaoLocalLocationClient kakaoLocalLocationClient;

    public List<LocationSearchResponse> search(String query, int limit) {
        validateQuery(query);
        validatePositive(limit);

        int boundedLimit = Math.min(limit, MAX_LIMIT);
        return kakaoLocalLocationClient.searchByKeyword(query, boundedLimit).stream()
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
}
