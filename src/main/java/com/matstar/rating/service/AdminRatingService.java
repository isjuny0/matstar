package com.matstar.rating.service;

import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.entity.RatingEntity;
import com.matstar.rating.repository.RatingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminRatingService {

    private final RatingRepository ratingRepository;

    @Transactional
    public void deleteRating(Long ratingId) {
        RatingEntity rating = ratingRepository.findById(ratingId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
        ratingRepository.delete(rating);
    }
}
