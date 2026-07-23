package com.matstar.rating.service;

import com.matstar.auth.entity.ProfileEntity;
import com.matstar.auth.entity.ProfileStatus;
import com.matstar.auth.repository.ProfileRepository;
import com.matstar.friend.entity.FollowEntity;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.api.dto.MapRatingPageResponse;
import com.matstar.rating.api.dto.MapRatingPinResponse;
import com.matstar.rating.repository.MapRatingPinView;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.restaurant.support.RestaurantCategoryNormalizer;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MapRatingQueryService {

    private final ProfileRepository profileRepository;
    private final RatingRepository ratingRepository;
    private final RatingResponseMapper ratingResponseMapper;

    @Transactional(readOnly = true)
    public MapRatingPageResponse getMapRatings(
            Long profileId,
            String bbox,
            Long cursor,
            String category,
            int limit
    ) {
        loadProfile(profileId);

        MapRatingBounds bounds = parseBounds(bbox);
        validateLimit(limit);

        List<MapRatingPinView> rows = ratingRepository.findVisibleRatingPinsByViewport(
                profileId,
                bounds.southLatitude(),
                bounds.northLatitude(),
                bounds.westLongitude(),
                bounds.eastLongitude(),
                cursor,
                normalizeCategoryKey(category),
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

    private ProfileEntity loadProfile(Long profileId) {
        return profileRepository.findById(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

    private String normalizeCategoryKey(String category) {
        return StringUtils.hasText(category) ? RestaurantCategoryNormalizer.normalizeCategoryKey(category) : null;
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
