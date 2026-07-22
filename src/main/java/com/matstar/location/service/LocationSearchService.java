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

    public List<LocationSearchResponse> search(String query, double latitude, double longitude) {
        if (query == null || query.isBlank()) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }

        return kakaoLocalLocationClient.searchByAddress(query.trim()).stream()
                .map(candidate -> new LocationSearchResponse(
                        candidate.name(),
                        candidate.latitude(),
                        candidate.longitude(),
                        calculateDistanceMeters(latitude, longitude, candidate.latitude(), candidate.longitude())
                ))
                .toList();
    }

    private long calculateDistanceMeters(double fromLatitude, double fromLongitude, Double toLatitude, Double toLongitude) {
        if (toLatitude == null || toLongitude == null) {
            return 0L;
        }

        double earthRadiusMeters = 6_371_000d;
        double latitudeDelta = Math.toRadians(toLatitude - fromLatitude);
        double longitudeDelta = Math.toRadians(toLongitude - fromLongitude);
        double fromLatitudeRadians = Math.toRadians(fromLatitude);
        double toLatitudeRadians = Math.toRadians(toLatitude);

        double a = Math.sin(latitudeDelta / 2) * Math.sin(latitudeDelta / 2)
                + Math.cos(fromLatitudeRadians) * Math.cos(toLatitudeRadians)
                * Math.sin(longitudeDelta / 2) * Math.sin(longitudeDelta / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return Math.round(earthRadiusMeters * c);
    }
}
