package com.matstar.rating.service;

import com.matstar.rating.api.dto.MapRatingPageResponse;
import com.matstar.rating.api.dto.RatingCreateRequest;
import com.matstar.rating.api.dto.RatingListResponse;
import com.matstar.rating.api.dto.RatingResponse;
import com.matstar.rating.api.dto.RatingUpdateRequest;
import com.matstar.rating.api.dto.RestaurantRatingsResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class RatingService {

    private final RatingWriteService ratingWriteService;
    private final RatingQueryService ratingQueryService;
    private final MapRatingQueryService mapRatingQueryService;

    public RatingResponse createRating(Long profileId, String idempotencyKey, RatingCreateRequest request) {
        return ratingWriteService.createRating(profileId, idempotencyKey, request);
    }

    public RatingResponse updateRating(Long profileId, Long ratingId, RatingUpdateRequest request) {
        return ratingWriteService.updateRating(profileId, ratingId, request);
    }

    public void deleteRating(Long profileId, Long ratingId) {
        ratingWriteService.deleteRating(profileId, ratingId);
    }

    public List<RatingListResponse> getMyRatings(Long profileId) {
        return ratingQueryService.getMyRatings(profileId);
    }

    public RestaurantRatingsResponse getRestaurantRatings(Long profileId, Long restaurantId) {
        return ratingQueryService.getRestaurantRatings(profileId, restaurantId);
    }

    public MapRatingPageResponse getMapRatings(
            Long profileId,
            String bbox,
            Long cursor,
            String category,
            int limit
    ) {
        return mapRatingQueryService.getMapRatings(profileId, bbox, cursor, category, limit);
    }
}
