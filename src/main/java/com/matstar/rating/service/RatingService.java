package com.matstar.rating.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.entity.ProfileEntity;
import com.matstar.auth.repository.ProfileRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.api.dto.RatingCreateRequest;
import com.matstar.rating.api.dto.RatingResponse;
import com.matstar.rating.entity.IdempotencyRecordEntity;
import com.matstar.rating.entity.IdempotencyRecordId;
import com.matstar.rating.entity.RatingEntity;
import com.matstar.rating.repository.IdempotencyRecordRepository;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class RatingService {

    private static final Duration IDEMPOTENCY_TTL = Duration.ofHours(24);
    private static final BigDecimal MAX_SCORE = BigDecimal.valueOf(5.0);
    private static final BigDecimal MIN_SCORE = BigDecimal.valueOf(1.0);
    private static final BigDecimal HALF_STEP = BigDecimal.valueOf(0.5);

    private final ProfileRepository profileRepository;
    private final RestaurantRepository restaurantRepository;
    private final RatingRepository ratingRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public RatingResponse createRating(Long profileId, String idempotencyKey, RatingCreateRequest request) {
        validateProfileId(profileId);
        validateIdempotencyKey(idempotencyKey);
        validateScore(request.score());

        String normalizedReview = normalizeReview(request.review());
        String requestHash = hashRequest(profileId, request.restaurantId(), request.score(), normalizedReview);
        Instant now = Instant.now();

        IdempotencyRecordEntity existingRecord = idempotencyRecordRepository
                .findByIdUserIdAndIdIdempotencyKey(profileId, idempotencyKey)
                .orElse(null);
        if (existingRecord != null) {
            if (existingRecord.isExpired(now)) {
                idempotencyRecordRepository.delete(existingRecord);
                idempotencyRecordRepository.flush();
            } else if (!existingRecord.getRequestHash().equals(requestHash)) {
                throw new ApiException(GlobalErrorCode.CONFLICT);
            } else {
                return deserialize(existingRecord.getResponseBody());
            }
        }

        ProfileEntity profile = profileRepository.findById(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
        RestaurantEntity restaurant = restaurantRepository.findById(request.restaurantId())
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));

        if (ratingRepository.existsByProfileIdAndRestaurantId(profileId, restaurant.getId())) {
            throw new ApiException(GlobalErrorCode.DUPLICATE_RATING);
        }

        RatingEntity rating = new RatingEntity(profile, restaurant, request.score(), normalizedReview, now);
        RatingEntity savedRating;
        try {
            savedRating = ratingRepository.save(rating);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(GlobalErrorCode.DUPLICATE_RATING);
        }
        RatingResponse response = new RatingResponse(
                savedRating.getId(),
                restaurant.getId(),
                savedRating.getScore(),
                savedRating.getReview(),
                savedRating.getVisitedAt()
        );

        IdempotencyRecordEntity record = new IdempotencyRecordEntity(
                new IdempotencyRecordId(profileId, idempotencyKey),
                requestHash,
                200,
                serialize(response),
                now.plus(IDEMPOTENCY_TTL)
        );
        idempotencyRecordRepository.save(record);
        return response;
    }

    private void validateProfileId(Long profileId) {
        if (profileId == null) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
    }

    private void validateIdempotencyKey(String idempotencyKey) {
        if (!StringUtils.hasText(idempotencyKey) || idempotencyKey.length() > 120) {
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

        String normalized = review.trim();
        if (normalized.length() > 100) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
        return normalized;
    }

    private String hashRequest(Long profileId, Long restaurantId, BigDecimal score, String review) {
        String payload = profileId + "|" + restaurantId + "|" + score.stripTrailingZeros().toPlainString() + "|" + (review == null ? "" : review);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
    }

    private String serialize(RatingResponse response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException ex) {
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
    }

    private RatingResponse deserialize(String responseBody) {
        try {
            return objectMapper.readValue(responseBody, RatingResponse.class);
        } catch (JsonProcessingException ex) {
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
    }
}
