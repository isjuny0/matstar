package com.matstar.location.service;

import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.location.api.dto.LocationSearchResponse;
import com.matstar.location.domain.LocationSearchCandidate;
import com.matstar.location.domain.LocationSearchType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class LocationSearchService {

    private static final int MAX_RESULT_SIZE = 10;

    private final KakaoLocalLocationClient kakaoLocalLocationClient;

    public List<LocationSearchResponse> search(String query, double latitude, double longitude) {
        if (query == null || query.isBlank()) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }

        String normalizedQuery = query.trim();
        Map<String, LocationSearchCandidate> candidatesByLocation = Stream.concat(
                        kakaoLocalLocationClient.searchByAddress(normalizedQuery).stream(),
                        kakaoLocalLocationClient.searchSubwayStations(normalizedQuery).stream()
                )
                .sorted(locationComparator(normalizedQuery))
                .collect(LinkedHashMap::new, (locations, candidate) ->
                                locations.putIfAbsent(locationKey(candidate), candidate),
                        LinkedHashMap::putAll);

        return candidatesByLocation.values().stream()
                .limit(MAX_RESULT_SIZE)
                .map(candidate -> new LocationSearchResponse(
                        candidate.type().getGroup(),
                        candidate.type(),
                        candidate.name(),
                        candidate.subtitle(),
                        candidate.latitude(),
                        candidate.longitude(),
                        calculateDistanceMeters(latitude, longitude, candidate.latitude(), candidate.longitude())
                ))
                .toList();
    }

    private Comparator<LocationSearchCandidate> locationComparator(String query) {
        return Comparator
                .comparingInt((LocationSearchCandidate candidate) -> searchPriority(candidate, query))
                .thenComparing(LocationSearchCandidate::name);
    }

    private int searchPriority(LocationSearchCandidate candidate, String query) {
        if (candidate.type() == LocationSearchType.ADMINISTRATIVE_AREA && isExactMatch(candidate.name(), query)) {
            return 0;
        }
        if (candidate.type() == LocationSearchType.SUBWAY_STATION) {
            return 1;
        }
        if (candidate.type() == LocationSearchType.ADDRESS) {
            return 2;
        }
        return 3;
    }

    private boolean isExactMatch(String candidateName, String query) {
        return normalize(candidateName).equals(normalize(query));
    }

    private String normalize(String value) {
        return value.replaceAll("\\s+", "");
    }

    private String locationKey(LocationSearchCandidate candidate) {
        return candidate.latitude() + ":" + candidate.longitude();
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
