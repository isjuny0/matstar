package com.matstar.rating.service;

import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.feed.service.FriendActivityService;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.api.dto.RatingCreateRequest;
import com.matstar.rating.api.dto.RatingResponse;
import com.matstar.rating.api.dto.RatingUpdateRequest;
import com.matstar.rating.entity.IdempotencyRecordEntity;
import com.matstar.rating.entity.RatingEntity;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class RatingWriteService {

    private static final BigDecimal MAX_SCORE = BigDecimal.valueOf(5.0);
    private static final BigDecimal MIN_SCORE = BigDecimal.valueOf(1.0);
    private static final BigDecimal HALF_STEP = BigDecimal.valueOf(0.5);

    private final ProfileRepository profileRepository;
    private final RestaurantRepository restaurantRepository;
    private final RatingRepository ratingRepository;
    private final RatingIdempotencyService ratingIdempotencyService;
    private final RatingResponseMapper ratingResponseMapper;
    private final FriendActivityService friendActivityService;

    @Transactional
    public RatingResponse createRating(Long profileId, String idempotencyKey, RatingCreateRequest request) {
        validateCreateRequest(profileId, idempotencyKey, request);

        String normalizedReview = normalizeReview(request.review());
        validateReviewLength(normalizedReview);

        String requestHash = ratingIdempotencyService.hashRequest(profileId, request.restaurantId(), request.score(), normalizedReview);
        Instant now = Instant.now();

        IdempotencyRecordEntity claimedRecord = ratingIdempotencyService.claimOrLoad(profileId, idempotencyKey, requestHash, now);
        if (claimedRecord.isCompleted()) {
            return ratingIdempotencyService.deserializeResponse(claimedRecord.getResponseBody());
        }

        RatingTargets targets = loadProfileAndRestaurant(profileId, request.restaurantId());
        if (ratingRepository.existsByProfileIdAndRestaurantId(profileId, targets.restaurant().getId())) {
            throw new ApiException(GlobalErrorCode.DUPLICATE_RATING);
        }

        RatingEntity rating = createAndSaveRating(targets.profile(), targets.restaurant(), request.score(), normalizedReview, now);
        friendActivityService.recordRatingCreated(rating);
        RatingResponse response = ratingResponseMapper.toRatingResponse(rating);
        claimedRecord.complete(ratingIdempotencyService.serializeResponse(response));
        return response;
    }

    @Transactional
    public RatingResponse updateRating(Long profileId, Long ratingId, RatingUpdateRequest request) {
        validateUpdateRequest(profileId, ratingId, request);

        String normalizedReview = normalizeReview(request.review());
        validateReviewLength(normalizedReview);

        RatingEntity rating = loadOwnedRating(profileId, ratingId);
        rating.updateFrom(request.score(), normalizedReview);
        return ratingResponseMapper.toRatingResponse(rating);
    }

    @Transactional
    public void deleteRating(Long profileId, Long ratingId) {
        validateDeleteRequest(profileId, ratingId);

        RatingEntity rating = loadOwnedRating(profileId, ratingId);
        ratingRepository.delete(rating);
    }

    private void validateCreateRequest(Long profileId, String idempotencyKey, RatingCreateRequest request) {
        if (profileId == null) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
        if (request == null) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
        if (!StringUtils.hasText(idempotencyKey) || idempotencyKey.length() > 120) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
        validateScore(request.score());
    }

    private void validateUpdateRequest(Long profileId, Long ratingId, RatingUpdateRequest request) {
        if (profileId == null) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
        if (ratingId == null) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
        if (request == null) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
        validateScore(request.score());
    }

    private void validateDeleteRequest(Long profileId, Long ratingId) {
        if (profileId == null) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
        if (ratingId == null) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }

    private void validateScore(BigDecimal score) {
        if (score == null
                || score.compareTo(MIN_SCORE) < 0
                || score.compareTo(MAX_SCORE) > 0
                || score.remainder(HALF_STEP).compareTo(BigDecimal.ZERO) != 0) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }

    private String normalizeReview(String review) {
        if (!StringUtils.hasText(review)) {
            return null;
        }

        return review.trim();
    }

    private void validateReviewLength(String review) {
        if (review != null && review.length() > 100) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }

    private RatingTargets loadProfileAndRestaurant(Long profileId, Long restaurantId) {
        ProfileEntity profile = profileRepository.findById(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
        RestaurantEntity restaurant = restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
        return new RatingTargets(profile, restaurant);
    }

    private RatingEntity loadOwnedRating(Long profileId, Long ratingId) {
        RatingEntity rating = ratingRepository.findById(ratingId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
        if (!rating.getProfile().getId().equals(profileId)) {
            throw new ApiException(GlobalErrorCode.FORBIDDEN);
        }
        return rating;
    }

    private RatingEntity createAndSaveRating(
            ProfileEntity profile,
            RestaurantEntity restaurant,
            BigDecimal score,
            String review,
            Instant now
    ) {
        RatingEntity rating = new RatingEntity(profile, restaurant, score, review, now);
        RatingEntity savedRating;
        try {
            savedRating = ratingRepository.save(rating);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(GlobalErrorCode.DUPLICATE_RATING);
        }
        return savedRating;
    }

    private record RatingTargets(ProfileEntity profile, RestaurantEntity restaurant) {
    }
}
