package com.matstar.rating.api;

import com.matstar.auth.domain.AuthenticatedProfile;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import com.matstar.rating.api.dto.MapRatingPageResponse;
import com.matstar.rating.service.RatingService;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/map")
@Validated
@RequiredArgsConstructor
public class MapRatingController {

    private static final int MAX_LIMIT = 50;

    private final RatingService ratingService;

    @GetMapping("/ratings")
    public ResponseDto<MapRatingPageResponse> ratings(
            @AuthenticationPrincipal AuthenticatedProfile authenticatedProfile,
            @NotBlank @RequestParam String bbox,
            @RequestParam(defaultValue = "ALL") String scope,
            @DecimalMin("1.0") @DecimalMax("5.0") @RequestParam(defaultValue = "1.0") BigDecimal minScore,
            @RequestParam(required = false) Long cursor,
            @Positive @RequestParam(defaultValue = "30") int limit
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                ratingService.getMapRatings(
                        authenticatedProfile.profileId(),
                        bbox,
                        scope,
                        minScore,
                        cursor,
                        Math.min(limit, MAX_LIMIT)
                )
        );
    }
}
