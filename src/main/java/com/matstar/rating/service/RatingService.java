package com.matstar.rating.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.entity.ProfileEntity;
import com.matstar.auth.entity.ProfileStatus;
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
import com.matstar.rating.entity.RatingEntity;
import com.matstar.rating.repository.MapRatingPinView;
import com.matstar.rating.repository.IdempotencyRecordRepository;
import com.matstar.rating.repository.RatingRepository;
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
        return createRatingInternal(profileId, idempotencyKey, request);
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
                        ProfileStatus.ACTIVE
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
                ProfileStatus.ACTIVE,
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

        IdempotencyRecordEntity claimedRecord = claimIdempotencyRecord(profileId, idempotencyKey, requestHash, now);
        if (claimedRecord.isCompleted()) {
            return deserialize(claimedRecord.getResponseBody());
        }

        RatingTargets targets = loadProfileAndRestaurant(profileId, request.restaurantId());
        if (ratingRepository.existsByProfileIdAndRestaurantId(profileId, targets.restaurant().getId())) {
            throw new ApiException(GlobalErrorCode.DUPLICATE_RATING);
        }

        RatingResponse response = createAndSaveRating(targets.profile(), targets.restaurant(), request.score(), normalizedReview, now);
        claimedRecord.complete(serialize(response));
        return response;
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
        if (!existingRecord.isCompleted()) {
            throw new ApiException(GlobalErrorCode.CONFLICT);
        }
        return deserialize(existingRecord.getResponseBody());
    }

    private IdempotencyRecordEntity claimIdempotencyRecord(
            Long profileId,
            String idempotencyKey,
            String requestHash,
            Instant now
    ) {
        if (tryInsertIdempotencyRecord(profileId, idempotencyKey, requestHash, now)) {
            return loadExistingIdempotencyRecord(profileId, idempotencyKey);
        }

        IdempotencyRecordEntity existingRecord = loadExistingIdempotencyRecord(profileId, idempotencyKey);
        if (existingRecord == null) {
            if (tryInsertIdempotencyRecord(profileId, idempotencyKey, requestHash, now)) {
                return loadExistingIdempotencyRecord(profileId, idempotencyKey);
            }
            throw new ApiException(GlobalErrorCode.CONFLICT);
        }
        if (existingRecord.isExpired(now)) {
            idempotencyRecordRepository.delete(existingRecord);
            idempotencyRecordRepository.flush();
            if (tryInsertIdempotencyRecord(profileId, idempotencyKey, requestHash, now)) {
                return loadExistingIdempotencyRecord(profileId, idempotencyKey);
            }
            throw new ApiException(GlobalErrorCode.CONFLICT);
        }
        if (!existingRecord.getRequestHash().equals(requestHash)) {
            throw new ApiException(GlobalErrorCode.CONFLICT);
        }
        if (!existingRecord.isCompleted()) {
            throw new ApiException(GlobalErrorCode.CONFLICT);
        }
        return existingRecord;
    }

    private boolean tryInsertIdempotencyRecord(
            Long profileId,
            String idempotencyKey,
            String requestHash,
            Instant now
    ) {
        return idempotencyRecordRepository.insertIfAbsent(
                profileId,
                idempotencyKey,
                requestHash,
                now.plus(IDEMPOTENCY_TTL),
                now
        ) == 1;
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
        String address = normalizeAddress(pinView.getAddress());
        String cadastralAddress = normalizeAddress(pinView.getCadastralAddress());

        return new MapRatingPinResponse(
                pinView.getRestaurantId(),
                pinView.getName(),
                pinView.getCategory(),
                address,
                resolveRegionKey(firstNonBlank(cadastralAddress, address)),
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

    private String normalizeAddress(String address) {
        if (!StringUtils.hasText(address)) {
            return null;
        }
        return address.trim();
    }

    private String firstNonBlank(String first, String second) {
        if (StringUtils.hasText(first)) {
            return first;
        }
        return second;
    }

    private String resolveRegionKey(String address) {
        if (!StringUtils.hasText(address)) {
            return null;
        }

        String[] parts = address.trim().split("\\s+");
        if (parts.length == 0) {
            return null;
        }

        List<String> regionParts = new ArrayList<>();

        String province = resolveProvince(parts[0]);
        if (province != null) {
            regionParts.add(province);
        } else if (isAdministrativeUnit(parts[0])) {
            regionParts.add(parts[0]);
        }

        String district = findFirstMatchingPart(parts, 1, part -> part.endsWith("시") || part.endsWith("군") || part.endsWith("구"));
        if (district != null) {
            regionParts.add(district);
        }

        String neighborhood = findFirstMatchingPart(parts, 2, part -> part.endsWith("읍") || part.endsWith("면") || part.endsWith("동") || part.endsWith("리"));
        if (neighborhood != null) {
            regionParts.add(neighborhood);
        }

        if (regionParts.isEmpty()) {
            return null;
        }
        return String.join(" > ", regionParts);
    }

    private String resolveProvince(String value) {
        return switch (value) {
            case "서울" -> "서울특별시";
            case "부산" -> "부산광역시";
            case "대구" -> "대구광역시";
            case "인천" -> "인천광역시";
            case "광주" -> "광주광역시";
            case "대전" -> "대전광역시";
            case "울산" -> "울산광역시";
            case "세종" -> "세종특별자치시";
            case "경기" -> "경기도";
            case "강원" -> "강원도";
            case "충북" -> "충청북도";
            case "충남" -> "충청남도";
            case "전북" -> "전북특별자치도";
            case "전남" -> "전라남도";
            case "경북" -> "경상북도";
            case "경남" -> "경상남도";
            case "제주" -> "제주특별자치도";
            default -> isAdministrativeUnit(value) ? value : null;
        };
    }

    private boolean isAdministrativeUnit(String value) {
        return value.endsWith("특별시")
                || value.endsWith("광역시")
                || value.endsWith("특별자치시")
                || value.endsWith("도");
    }

    private String findFirstMatchingPart(String[] parts, int startIndex, java.util.function.Predicate<String> predicate) {
        for (int i = startIndex; i < parts.length; i++) {
            if (predicate.test(parts[i])) {
                return parts[i];
            }
        }
        return null;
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
