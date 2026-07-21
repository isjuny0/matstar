package com.matstar.location.service;

import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.location.api.dto.LocationSearchResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class LocationSearchService {

    private final KakaoLocalLocationClient kakaoLocalLocationClient;

    public List<LocationSearchResponse> search(String query) {
        if (query == null || query.isBlank()) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }

        return kakaoLocalLocationClient.searchByAddress(query.trim()).stream()
                .map(candidate -> new LocationSearchResponse(
                        candidate.name(),
                        candidate.latitude(),
                        candidate.longitude()
                ))
                .toList();
    }
}
