package com.matstar.rating.api;

import com.matstar.auth.profile.principal.ProfilePrincipal;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import com.matstar.rating.api.dto.RatingCreateRequest;
import com.matstar.rating.api.dto.MyRatingPageResponse;
import com.matstar.rating.api.dto.RatingResponse;
import com.matstar.rating.api.dto.RestaurantRatingsResponse;
import com.matstar.rating.api.dto.RatingUpdateRequest;
import com.matstar.rating.service.RatingService;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ratings")
@Validated
@RequiredArgsConstructor
public class RatingController {

    private static final int MAX_MY_RATINGS_SIZE = 50;

    private final RatingService ratingService;

    @GetMapping("/me")
    public ResponseDto<MyRatingPageResponse> myRatings(
            @AuthenticationPrincipal ProfilePrincipal profilePrincipal,
            @RequestParam(required = false) String cursor,
            @Positive @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                ratingService.getMyRatings(profilePrincipal.profileId(), cursor, Math.min(size, MAX_MY_RATINGS_SIZE))
        );
    }

    @GetMapping("/restaurants/{restaurantId}")
    public ResponseDto<RestaurantRatingsResponse> ratingsByRestaurant(
            @AuthenticationPrincipal ProfilePrincipal profilePrincipal,
            @Positive @PathVariable Long restaurantId
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                ratingService.getRestaurantRatings(profilePrincipal.profileId(), restaurantId)
        );
    }

    @PostMapping
    public ResponseDto<RatingResponse> create(
            @AuthenticationPrincipal ProfilePrincipal profilePrincipal,
            @NotBlank @Size(max = 120) @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody RatingCreateRequest request
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.CREATE_SUCCESS,
                ratingService.createRating(profilePrincipal.profileId(), idempotencyKey, request)
        );
    }

    @PatchMapping("/{ratingId}")
    public ResponseDto<RatingResponse> update(
            @AuthenticationPrincipal ProfilePrincipal profilePrincipal,
            @Positive @PathVariable Long ratingId,
            @Valid @RequestBody RatingUpdateRequest request
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.UPDATE_SUCCESS,
                ratingService.updateRating(profilePrincipal.profileId(), ratingId, request)
        );
    }

    @DeleteMapping("/{ratingId}")
    public ResponseDto<Void> delete(
            @AuthenticationPrincipal ProfilePrincipal profilePrincipal,
            @Positive @PathVariable Long ratingId
    ) {
        ratingService.deleteRating(profilePrincipal.profileId(), ratingId);
        return ResponseDto.ofSuccess(SuccessMessage.DELETE_SUCCESS);
    }
}
