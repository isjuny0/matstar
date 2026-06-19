package com.matstar.restaurant.api;

import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.restaurant.api.dto.RestaurantResponse;
import com.matstar.restaurant.service.RestaurantService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/restaurants")
@RequiredArgsConstructor
public class RestaurantController {

    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 50;
    private static final int DEFAULT_RADIUS_METERS = 1000;

    private final RestaurantService restaurantService;

    @GetMapping("/nearby")
    public ResponseDto<List<RestaurantResponse>> nearby(
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng,
            @RequestParam(required = false) Integer radiusMeters,
            @RequestParam(required = false) Integer limit
    ) {
        double resolvedLatitude = resolveCoordinate(latitude, lat);
        double resolvedLongitude = resolveCoordinate(longitude, lng);
        int resolvedRadiusMeters = resolvePositiveInteger(radiusMeters, DEFAULT_RADIUS_METERS, "radiusMeters");
        int resolvedLimit = resolvePositiveInteger(limit, DEFAULT_LIMIT, "limit");

        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                restaurantService.findNearby(resolvedLatitude, resolvedLongitude, resolvedRadiusMeters, Math.min(resolvedLimit, MAX_LIMIT))
        );
    }

    @GetMapping("/search")
    public ResponseDto<List<RestaurantResponse>> search(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng,
            @RequestParam(required = false) Integer limit
    ) {
        String resolvedQuery = resolveQuery(query, keyword);
        Double resolvedLatitude = latitude != null ? latitude : lat;
        Double resolvedLongitude = longitude != null ? longitude : lng;
        int resolvedLimit = resolvePositiveInteger(limit, DEFAULT_LIMIT, "limit");

        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                restaurantService.search(resolvedQuery, resolvedLatitude, resolvedLongitude, Math.min(resolvedLimit, MAX_LIMIT))
        );
    }

    private double resolveCoordinate(Double primary, Double fallback) {
        Double resolved = primary != null ? primary : fallback;
        if (resolved == null) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
        return resolved;
    }

    private int resolvePositiveInteger(Integer value, int defaultValue, String fieldName) {
        int resolved = value == null ? defaultValue : value;
        if (resolved <= 0) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
        return resolved;
    }

    private String resolveQuery(String query, String keyword) {
        String resolved = query != null && !query.isBlank() ? query : keyword;
        if (resolved == null || resolved.isBlank()) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
        return resolved.trim();
    }
}
