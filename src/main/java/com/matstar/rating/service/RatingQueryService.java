package com.matstar.rating.service;

import com.matstar.auth.entity.ProfileEntity;
import com.matstar.auth.entity.ProfileStatus;
import com.matstar.auth.repository.ProfileRepository;
import com.matstar.friend.entity.FollowEntity;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.api.dto.RatingListResponse;
import com.matstar.rating.api.dto.RestaurantRatingsResponse;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.restaurant.repository.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class RatingQueryService {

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

    private ProfileEntity loadProfile(Long profileId) {
        return profileRepository.findById(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

    private void loadRestaurant(Long restaurantId) {
        restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

}
