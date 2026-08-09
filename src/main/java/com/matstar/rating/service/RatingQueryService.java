package com.matstar.rating.service;

import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.profile.entity.ProfileStatus;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.api.dto.RatingListResponse;
import com.matstar.rating.api.dto.RestaurantRatingsResponse;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.restaurant.entity.RestaurantEntity;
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
        RestaurantEntity restaurant = loadRestaurant(restaurantId);
        RatingListResponse myRating = ratingRepository.findMyByRestaurantIdAndProfileId(profileId, restaurantId)
                .map(ratingResponseMapper::toRatingListResponse)
                .orElse(null);
        List<RatingListResponse> friendRatings = ratingRepository.findVisibleFriendRatingsByRestaurantIdOrderByVisitedAtDescIdDesc(
                        profileId,
                        restaurantId,
                        ProfileStatus.ACTIVE
                ).stream()
                .map(ratingResponseMapper::toRatingListResponse)
                .toList();

        return new RestaurantRatingsResponse(
                restaurant.getId(),
                restaurant.getName(),
                restaurant.getCategory(),
                restaurant.getLatitude(),
                restaurant.getLongitude(),
                myRating,
                friendRatings
        );
    }

    private ProfileEntity loadProfile(Long profileId) {
        return profileRepository.findById(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

    private RestaurantEntity loadRestaurant(Long restaurantId) {
        return restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

}
