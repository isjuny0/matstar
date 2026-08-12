package com.matstar.restaurant.api;

import com.matstar.auth.profile.principal.ProfilePrincipal;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import com.matstar.restaurant.api.dto.RestaurantSavePageResponse;
import com.matstar.restaurant.service.RestaurantSaveService;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/restaurant-saves")
@Validated
@RequiredArgsConstructor
public class RestaurantSaveController {

    private static final int MAX_LIMIT = 50;

    private final RestaurantSaveService restaurantSaveService;

    @PutMapping("/{restaurantId}")
    public ResponseDto<Void> save(
            @AuthenticationPrincipal ProfilePrincipal profilePrincipal,
            @Positive @PathVariable Long restaurantId
    ) {
        restaurantSaveService.save(profilePrincipal.profileId(), restaurantId);
        return ResponseDto.ofSuccess(SuccessMessage.OPERATION_SUCCESS);
    }

    @DeleteMapping("/{restaurantId}")
    public ResponseDto<Void> delete(
            @AuthenticationPrincipal ProfilePrincipal profilePrincipal,
            @Positive @PathVariable Long restaurantId
    ) {
        restaurantSaveService.delete(profilePrincipal.profileId(), restaurantId);
        return ResponseDto.ofSuccess(SuccessMessage.DELETE_SUCCESS);
    }

    @GetMapping
    public ResponseDto<RestaurantSavePageResponse> getSavedRestaurants(
            @AuthenticationPrincipal ProfilePrincipal profilePrincipal,
            @Positive @RequestParam(required = false) Long cursor,
            @Positive @RequestParam(defaultValue = "30") int limit
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                restaurantSaveService.getSavedRestaurants(profilePrincipal.profileId(), cursor, Math.min(limit, MAX_LIMIT))
        );
    }
}
