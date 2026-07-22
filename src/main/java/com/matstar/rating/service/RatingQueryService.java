package com.matstar.rating.service;

import com.matstar.auth.entity.ProfileEntity;
import com.matstar.auth.entity.ProfileStatus;
import com.matstar.auth.repository.ProfileRepository;
import com.matstar.friend.entity.FollowEntity;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.api.dto.MapRatingPageResponse;
import com.matstar.rating.api.dto.MapRatingScope;
import com.matstar.rating.api.dto.RatingListResponse;
import com.matstar.rating.api.dto.RestaurantRatingsResponse;
import com.matstar.rating.api.dto.MapRatingPinResponse;
import com.matstar.rating.repository.MapRatingPinView;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.restaurant.repository.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RatingQueryService {

    private static final BigDecimal MAX_SCORE = BigDecimal.valueOf(5.0);
    private static final BigDecimal MIN_SCORE = BigDecimal.valueOf(1.0);
    private static final BigDecimal HALF_STEP = BigDecimal.valueOf(0.5);

    private final ProfileRepository profileRepository;
    private final RestaurantRepository restaurantRepository;
    private final RatingRepository ratingRepository;
    private final RatingResponseMapper ratingResponseMapper;

    @Transactional(readOnly = true)
    public List<RatingListResponse> getMyRatings(Long profileId) {
        loadProfile(profileId);
        return ratingRepository.findAllByProfileIdOrderByVisitedAtDescIdDesc(profileId).stream()
                .map(ratingResponseMapper::toRatingListResponse)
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
                .map(ratingResponseMapper::toRatingListResponse)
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
                .map(ratingResponseMapper::toMapRatingPinResponse)
                .toList());

        Long nextCursor = hasNext ? items.get(items.size() - 1).restaurantId() : null;
        return new MapRatingPageResponse(items, nextCursor, hasNext);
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

    private ProfileEntity loadProfile(Long profileId) {
        return profileRepository.findById(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

    private void loadRestaurant(Long restaurantId) {
        restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

    private MapRatingBounds parseBounds(String bbox) {
        if (bbox == null || bbox.isBlank()) {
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

            if (!Double.isFinite(westLongitude)
                    || !Double.isFinite(southLatitude)
                    || !Double.isFinite(eastLongitude)
                    || !Double.isFinite(northLatitude)) {
                throw new ApiException(GlobalErrorCode.BAD_REQUEST);
            }
            if (westLongitude < -180.0
                    || westLongitude > 180.0
                    || eastLongitude < -180.0
                    || eastLongitude > 180.0
                    || southLatitude < -90.0
                    || southLatitude > 90.0
                    || northLatitude < -90.0
                    || northLatitude > 90.0
                    || northLatitude < southLatitude
                    || eastLongitude < westLongitude) {
                throw new ApiException(GlobalErrorCode.BAD_REQUEST);
            }

            return new MapRatingBounds(southLatitude, northLatitude, westLongitude, eastLongitude);
        } catch (NumberFormatException ex) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }

    private record MapRatingBounds(double southLatitude, double northLatitude, double westLongitude, double eastLongitude) {
    }
}
