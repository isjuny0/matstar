package com.matstar.restaurant.api;

import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import com.matstar.restaurant.api.dto.RestaurantResponse;
import com.matstar.restaurant.service.RestaurantService;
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

    private static final int MAX_LIMIT = 50;

    private final RestaurantService restaurantService;

    @GetMapping("/nearby")
    public ResponseDto<List<RestaurantResponse>> nearby(
            @RequestParam double latitude,
            @RequestParam double longitude,
            @RequestParam @jakarta.validation.constraints.Positive int radiusMeters,
            @RequestParam @jakarta.validation.constraints.Positive int limit
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                restaurantService.findNearby(latitude, longitude, radiusMeters, Math.min(limit, MAX_LIMIT))
        );
    }

    @GetMapping("/search")
    public ResponseDto<List<RestaurantResponse>> search(
            @RequestParam @jakarta.validation.constraints.NotBlank String query,
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude,
            @RequestParam @jakarta.validation.constraints.Positive int limit
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                restaurantService.search(query, latitude, longitude, Math.min(limit, MAX_LIMIT))
        );
    }
}
