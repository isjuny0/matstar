package com.matstar.rating.service;

import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.profile.entity.ProfileStatus;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.api.dto.MyRatingPageResponse;
import com.matstar.rating.api.dto.MyRatingResponse;
import com.matstar.rating.api.dto.RatingListResponse;
import com.matstar.rating.api.dto.RestaurantRatingsResponse;
import com.matstar.rating.entity.RatingEntity;
import com.matstar.rating.repository.MyRatingSummaryView;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneId;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RatingQueryService {

    private final ProfileRepository profileRepository;
    private final RestaurantRepository restaurantRepository;
    private final RatingRepository ratingRepository;
    private final RatingResponseMapper ratingResponseMapper;

    @Transactional(readOnly = true)
    public MyRatingPageResponse getMyRatings(Long profileId, String cursor, int size) {
        loadProfile(profileId);
        MyRatingCursor decodedCursor = cursor == null ? null : MyRatingCursor.decode(cursor);

        List<RatingEntity> rows = loadMyRatingPage(profileId, decodedCursor, size);
        MyRatingSummaryView summary = ratingRepository.getMyRatingSummary(profileId);
        boolean hasNext = rows.size() > size;
        List<RatingEntity> pageRows = rows.subList(0, Math.min(rows.size(), size));
        List<MyRatingResponse> content = pageRows.stream()
                .map(this::toMyRatingResponse)
                .toList();
        String nextCursor = hasNext
                ? new MyRatingCursor(
                        pageRows.get(pageRows.size() - 1).getVisitedAt(),
                        pageRows.get(pageRows.size() - 1).getId()
                ).encode()
                : null;

        return new MyRatingPageResponse(
                content,
                nextCursor,
                hasNext,
                summary.getTotalCount(),
                toAverageScore(summary.getAverageScore())
        );
    }

    private List<RatingEntity> loadMyRatingPage(Long profileId, MyRatingCursor cursor, int size) {
        PageRequest pageRequest = PageRequest.of(0, size + 1);
        if (cursor == null) {
            return ratingRepository.findMyRatingsOrderByVisitedAtDescIdDesc(profileId, pageRequest);
        }
        return ratingRepository.findMyRatingsBeforeCursorOrderByVisitedAtDescIdDesc(
                profileId,
                cursor.visitedAt(),
                cursor.ratingId(),
                pageRequest
        );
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

    private MyRatingResponse toMyRatingResponse(RatingEntity rating) {
        RestaurantEntity restaurant = rating.getRestaurant();
        return new MyRatingResponse(
                rating.getId(),
                restaurant.getId(),
                restaurant.getName(),
                restaurant.getCategory(),
                rating.getScore(),
                rating.getReview(),
                rating.getVisitedAt().atZone(ZoneId.of("Asia/Seoul")).toLocalDate()
        );
    }

    private BigDecimal toAverageScore(Double averageScore) {
        if (averageScore == null) {
            return null;
        }
        return BigDecimal.valueOf(averageScore).setScale(1, RoundingMode.HALF_UP);
    }

}
