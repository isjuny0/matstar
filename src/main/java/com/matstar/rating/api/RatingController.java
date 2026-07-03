package com.matstar.rating.api;

import com.matstar.auth.domain.AuthenticatedProfile;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import com.matstar.rating.api.dto.MapRatingPinResponse;
import com.matstar.rating.api.dto.RatingCreateRequest;
import com.matstar.rating.api.dto.RatingListResponse;
import com.matstar.rating.api.dto.RatingResponse;
import com.matstar.rating.api.dto.RestaurantRatingsResponse;
import com.matstar.rating.api.dto.RatingUpdateRequest;
import com.matstar.rating.service.RatingService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/ratings")
@Validated
@RequiredArgsConstructor
public class RatingController {

    private final RatingService ratingService;

    @GetMapping("/me")
    public ResponseDto<List<RatingListResponse>> myRatings(
            @AuthenticationPrincipal AuthenticatedProfile authenticatedProfile
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                ratingService.getMyRatings(authenticatedProfile.profileId())
        );
    }

    @GetMapping("/restaurants/{restaurantId}")
    public ResponseDto<RestaurantRatingsResponse> ratingsByRestaurant(
            @AuthenticationPrincipal AuthenticatedProfile authenticatedProfile,
            @Positive @PathVariable Long restaurantId
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                ratingService.getRestaurantRatings(authenticatedProfile.profileId(), restaurantId)
        );
    }

    @GetMapping("/map/pins")
    public ResponseDto<List<MapRatingPinResponse>> mapPins(
            @AuthenticationPrincipal AuthenticatedProfile authenticatedProfile,
            @DecimalMax("90") @DecimalMin("-90") @RequestParam double northLatitude,
            @DecimalMax("90") @DecimalMin("-90") @RequestParam double southLatitude,
            @DecimalMax("180") @DecimalMin("-180") @RequestParam double eastLongitude,
            @DecimalMax("180") @DecimalMin("-180") @RequestParam double westLongitude
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                ratingService.getMapPins(authenticatedProfile.profileId(), northLatitude, southLatitude, eastLongitude, westLongitude)
        );
    }

    @PostMapping
    public ResponseDto<RatingResponse> create(
            @AuthenticationPrincipal AuthenticatedProfile authenticatedProfile,
            @NotBlank @Size(max = 120) @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody RatingCreateRequest request
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.CREATE_SUCCESS,
                ratingService.createRating(authenticatedProfile.profileId(), idempotencyKey, request)
        );
    }

    @PatchMapping("/{ratingId}")
    public ResponseDto<RatingResponse> update(
            @AuthenticationPrincipal AuthenticatedProfile authenticatedProfile,
            @Positive @PathVariable Long ratingId,
            @Valid @RequestBody RatingUpdateRequest request
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.UPDATE_SUCCESS,
                ratingService.updateRating(authenticatedProfile.profileId(), ratingId, request)
        );
    }

    @DeleteMapping("/{ratingId}")
    public ResponseDto<Void> delete(
            @AuthenticationPrincipal AuthenticatedProfile authenticatedProfile,
            @Positive @PathVariable Long ratingId
    ) {
        ratingService.deleteRating(authenticatedProfile.profileId(), ratingId);
        return ResponseDto.ofSuccess(SuccessMessage.DELETE_SUCCESS);
    }
}
