package com.matstar.restaurant.api;

import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import com.matstar.restaurant.api.dto.RestaurantResponse;
import com.matstar.restaurant.service.RestaurantService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/restaurants")
@Validated
@RequiredArgsConstructor
public class RestaurantController {

    private static final int MAX_LIMIT = 15;
    private static final int MAX_RADIUS_METERS = 300;

    private final RestaurantService restaurantService;

    @GetMapping("/nearby")
    public ResponseDto<List<RestaurantResponse>> nearby(
            @RequestParam double latitude,
            @RequestParam double longitude,
            @RequestParam @Positive int radiusMeters,
            @RequestParam @Positive int limit
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                restaurantService.findNearby(
                        latitude,
                        longitude,
                        Math.min(radiusMeters, MAX_RADIUS_METERS),
                        Math.min(limit, MAX_LIMIT)
                )
        );
    }

    @GetMapping("/search")
    public ResponseDto<List<RestaurantResponse>> search(
            @RequestParam @NotBlank String query,
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude,
            @RequestParam @Positive int limit
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                restaurantService.search(query, latitude, longitude, Math.min(limit, MAX_LIMIT))
        );
    }
}
