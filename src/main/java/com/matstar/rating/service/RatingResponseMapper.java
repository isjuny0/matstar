package com.matstar.rating.service;

import com.matstar.rating.api.dto.MapRatingPinResponse;
import com.matstar.rating.api.dto.RatingListResponse;
import com.matstar.rating.api.dto.RatingResponse;
import com.matstar.rating.entity.RatingEntity;
import com.matstar.rating.repository.MapRatingPinView;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Component
public class RatingResponseMapper {

    public RatingResponse toRatingResponse(RatingEntity rating) {
        return new RatingResponse(
                rating.getId(),
                rating.getRestaurant().getId(),
                rating.getScore(),
                rating.getReview(),
                rating.getVisitedAt()
        );
    }

    public RatingListResponse toRatingListResponse(RatingEntity rating) {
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

    public MapRatingPinResponse toMapRatingPinResponse(MapRatingPinView pinView) {
        BigDecimal averageScore = pinView.getAverageScore() == null
                ? null
                : BigDecimal.valueOf(pinView.getAverageScore()).setScale(1, RoundingMode.HALF_UP);

        return new MapRatingPinResponse(
                pinView.getRestaurantId(),
                pinView.getLatitude(),
                pinView.getLongitude(),
                averageScore
        );
    }
}
