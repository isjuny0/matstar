package com.matstar.rating.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.entity.ProfileEntity;
import com.matstar.auth.repository.ProfileRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.api.dto.MapRatingPageResponse;
import com.matstar.rating.api.dto.RatingCreateRequest;
import com.matstar.rating.api.dto.MapRatingPinResponse;
import com.matstar.rating.api.dto.RatingListResponse;
import com.matstar.rating.api.dto.RatingResponse;
import com.matstar.rating.api.dto.RatingUpdateRequest;
import com.matstar.rating.api.dto.RestaurantRatingsResponse;
import com.matstar.rating.api.dto.MapRatingScope;
import com.matstar.rating.entity.IdempotencyRecordEntity;
import com.matstar.rating.entity.IdempotencyRecordId;
import com.matstar.rating.entity.RatingEntity;
import com.matstar.rating.repository.MapRatingPinView;
import com.matstar.rating.repository.IdempotencyRecordRepository;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.report.domain.ReportTargetType;
import com.matstar.friend.entity.FollowEntity;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.HexFormat;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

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
    private final ConcurrentHashMap<String, ReentrantLock> idempotencyLocks = new ConcurrentHashMap<>();

    @Transactional
    public RatingResponse createRating(Long profileId, String idempotencyKey, RatingCreateRequest request) {
        return withIdempotencyLock(buildLockKey(profileId, idempotencyKey), () -> createRatingInternal(profileId, idempotencyKey, request));
    }

    @Transactional
    public RatingResponse updateRating(Long profileId, Long ratingId, RatingUpdateRequest request) {
        validateUpdateRequest(profileId, ratingId, request);

        String normalizedReview = normalizeReview(request.review());
        validateReviewLength(normalizedReview);

        RatingEntity rating = loadOwnedRating(profileId, ratingId);
        rating.updateFrom(request.score(), normalizedReview);
        return toResponse(rating);
    }

    @Transactional
    public void deleteRating(Long profileId, Long ratingId) {
        validateDeleteRequest(profileId, ratingId);

        RatingEntity rating = loadOwnedRating(profileId, ratingId);
        ratingRepository.delete(rating);
    }

    @Transactional(readOnly = true)
    public List<RatingListResponse> getMyRatings(Long profileId) {
        loadProfile(profileId);
        return ratingRepository.findAllByProfileIdOrderByVisitedAtDescIdDesc(profileId).stream()
                .map(this::toRatingListResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public RestaurantRatingsResponse getRestaurantRatings(Long profileId, Long restaurantId) {
        loadProfile(profileId);
        loadRestaurant(restaurantId);
        List<RatingListResponse> visibleRatings = ratingRepository.findVisibleByRestaurantIdOrderByVisitedAtDescIdDesc(
                        profileId,
                        restaurantId,
                        FollowEntity.ACCEPTED,
                        ReportTargetType.USER,
                        ReportTargetType.RATING
                ).stream()
                .map(this::toRatingListResponse)
                .toList();

        RatingListResponse myRating = visibleRatings.stream()
                .filter(rating -> rating.profileId().equals(profileId))
                .findFirst()
                .orElse(null);
        List<RatingListResponse> friendRatings = visibleRatings.stream()
                .filter(rating -> !rating.profileId().equals(profileId))
                .toList();

        return new RestaurantRatingsResponse(myRating, friendRatings);
    }

    @Transactional(readOnly = true)
    public MapRatingPageResponse getMapRatings(
            Long profileId,
            String bbox,
            String scope,
            BigDecimal minScore,
            Long cursor,
            int limit
    ) {
        loadProfile(profileId);

        MapRatingBounds bounds = parseBounds(bbox);
        MapRatingScope mapScope = MapRatingScope.from(scope);
        validateScore(minScore);
        validateLimit(limit);

        List<MapRatingPinView> rows = ratingRepository.findVisibleRatingPinsByViewport(
                profileId,
                bounds.southLatitude(),
                bounds.northLatitude(),
                bounds.westLongitude(),
                bounds.eastLongitude(),
                minScore,
                cursor,
                mapScope.name(),
                FollowEntity.ACCEPTED,
                ReportTargetType.USER,
                ReportTargetType.RATING,
                PageRequest.of(0, limit + 1)
        );

        boolean hasNext = rows.size() > limit;
        List<MapRatingPinResponse> items = new ArrayList<>(rows.subList(0, Math.min(rows.size(), limit)).stream()
                .map(this::toMapRatingPinResponse)
                .toList());

        Long nextCursor = hasNext ? items.get(items.size() - 1).restaurantId() : null;
        return new MapRatingPageResponse(items, nextCursor, hasNext);
    }

    private RatingResponse createRatingInternal(Long profileId, String idempotencyKey, RatingCreateRequest request) {
        validateCreateRequest(profileId, idempotencyKey, request);

        String normalizedReview = normalizeReview(request.review());
        validateReviewLength(normalizedReview);

        String requestHash = hashRequest(profileId, request.restaurantId(), request.score(), normalizedReview);
        Instant now = Instant.now();

        IdempotencyRecordEntity existingRecord = loadExistingIdempotencyRecord(profileId, idempotencyKey);
        RatingResponse existingResponse = handleExistingRecord(existingRecord, requestHash, now);
        if (existingResponse != null) {
            return existingResponse;
        }

        RatingTargets targets = loadProfileAndRestaurant(profileId, request.restaurantId());
        if (ratingRepository.existsByProfileIdAndRestaurantId(profileId, targets.restaurant().getId())) {
            throw new ApiException(GlobalErrorCode.DUPLICATE_RATING);
        }

        RatingResponse response = createAndSaveRating(targets.profile(), targets.restaurant(), request.score(), normalizedReview, now);
        saveIdempotencyRecord(profileId, idempotencyKey, requestHash, response, now);
        return response;
    }

    private String buildLockKey(Long profileId, String idempotencyKey) {
        return profileId + ":" + idempotencyKey;
    }

    private <T> T withIdempotencyLock(String lockKey, Supplier<T> action) {
        ReentrantLock lock = idempotencyLocks.computeIfAbsent(lockKey, ignored -> new ReentrantLock());
        lock.lock();
        try {
            return action.get();
        } finally {
            try {
                lock.unlock();
            } finally {
                if (!lock.isLocked() && !lock.hasQueuedThreads()) {
                    idempotencyLocks.remove(lockKey, lock);
                }
            }
        }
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

    private void validateLimit(int limit) {
        if (limit <= 0) {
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

    private IdempotencyRecordEntity loadExistingIdempotencyRecord(Long profileId, String idempotencyKey) {
        return idempotencyRecordRepository.findByIdUserIdAndIdIdempotencyKey(profileId, idempotencyKey)
                .orElse(null);
    }

    private RatingResponse handleExistingRecord(IdempotencyRecordEntity existingRecord, String requestHash, Instant now) {
        if (existingRecord == null) {
            return null;
        }
        if (existingRecord.isExpired(now)) {
            idempotencyRecordRepository.delete(existingRecord);
            idempotencyRecordRepository.flush();
            return null;
        }
        if (!existingRecord.getRequestHash().equals(requestHash)) {
            throw new ApiException(GlobalErrorCode.CONFLICT);
        }
        return deserialize(existingRecord.getResponseBody());
    }

    private RatingTargets loadProfileAndRestaurant(Long profileId, Long restaurantId) {
        ProfileEntity profile = profileRepository.findById(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
        RestaurantEntity restaurant = restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
        return new RatingTargets(profile, restaurant);
    }

    private ProfileEntity loadProfile(Long profileId) {
        return profileRepository.findById(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

    private RestaurantEntity loadRestaurant(Long restaurantId) {
        return restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

    private RatingEntity loadOwnedRating(Long profileId, Long ratingId) {
        RatingEntity rating = ratingRepository.findById(ratingId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
        if (!rating.getProfile().getId().equals(profileId)) {
            throw new ApiException(GlobalErrorCode.FORBIDDEN);
        }
        return rating;
    }

    private RatingResponse createAndSaveRating(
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
        return toResponse(savedRating);
    }

    private RatingResponse toResponse(RatingEntity rating) {
        return new RatingResponse(
                rating.getId(),
                rating.getRestaurant().getId(),
                rating.getScore(),
                rating.getReview(),
                rating.getVisitedAt()
        );
    }

    private RatingListResponse toRatingListResponse(RatingEntity rating) {
        return new RatingListResponse(
                rating.getId(),
                rating.getProfile().getId(),
                rating.getProfile().getNickname(),
                rating.getRestaurant().getId(),
                rating.getRestaurant().getName(),
                rating.getRestaurant().getAddress(),
                rating.getRestaurant().getCategory(),
                rating.getScore(),
                rating.getReview(),
                rating.getVisitedAt()
        );
    }

    private MapRatingPinResponse toMapRatingPinResponse(MapRatingPinView pinView) {
        long visibleRatingCount = pinView.getVisibleRatingCount() == null ? 0L : pinView.getVisibleRatingCount();
        long myRatingCount = pinView.getMyRatingCount() == null ? 0L : pinView.getMyRatingCount();
        BigDecimal averageScore = pinView.getAverageScore() == null
                ? null
                : BigDecimal.valueOf(pinView.getAverageScore()).setScale(1, RoundingMode.HALF_UP);

        return new MapRatingPinResponse(
                pinView.getRestaurantId(),
                pinView.getName(),
                pinView.getCategory(),
                pinView.getLatitude(),
                pinView.getLongitude(),
                visibleRatingCount,
                myRatingCount > 0,
                visibleRatingCount - myRatingCount,
                averageScore
        );
    }

    private MapRatingBounds parseBounds(String bbox) {
        if (!StringUtils.hasText(bbox)) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }

        String[] parts = bbox.split(",");
        if (parts.length != 4) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }

        try {
            double westLongitude = Double.parseDouble(parts[0].trim());
            double southLatitude = Double.parseDouble(parts[1].trim());
            double eastLongitude = Double.parseDouble(parts[2].trim());
            double northLatitude = Double.parseDouble(parts[3].trim());

            if (!isFiniteCoordinate(westLongitude)
                    || !isFiniteCoordinate(southLatitude)
                    || !isFiniteCoordinate(eastLongitude)
                    || !isFiniteCoordinate(northLatitude)) {
                throw new ApiException(GlobalErrorCode.BAD_REQUEST);
            }
            if (!isValidLongitude(westLongitude)
                    || !isValidLongitude(eastLongitude)
                    || !isValidLatitude(southLatitude)
                    || !isValidLatitude(northLatitude)
                    || northLatitude < southLatitude
                    || eastLongitude < westLongitude) {
                throw new ApiException(GlobalErrorCode.BAD_REQUEST);
            }

            return new MapRatingBounds(southLatitude, northLatitude, westLongitude, eastLongitude);
        } catch (NumberFormatException ex) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }

    private boolean isFiniteCoordinate(double coordinate) {
        return Double.isFinite(coordinate);
    }

    private boolean isValidLatitude(double latitude) {
        return latitude >= -90.0 && latitude <= 90.0;
    }

    private boolean isValidLongitude(double longitude) {
        return longitude >= -180.0 && longitude <= 180.0;
    }

    private void saveIdempotencyRecord(
            Long profileId,
            String idempotencyKey,
            String requestHash,
            RatingResponse response,
            Instant now
    ) {
        IdempotencyRecordEntity record = new IdempotencyRecordEntity(
                new IdempotencyRecordId(profileId, idempotencyKey),
                requestHash,
                serialize(response),
                now.plus(IDEMPOTENCY_TTL)
        );
        idempotencyRecordRepository.save(record);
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

    private record RatingTargets(ProfileEntity profile, RestaurantEntity restaurant) {
    }

    private record MapRatingBounds(double southLatitude, double northLatitude, double westLongitude, double eastLongitude) {
    }
}
