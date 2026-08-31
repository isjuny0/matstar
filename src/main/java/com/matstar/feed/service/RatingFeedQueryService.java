package com.matstar.feed.service;

import com.matstar.auth.profile.entity.ProfileStatus;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.feed.api.dto.RatingFeedActorResponse;
import com.matstar.feed.api.dto.RatingFeedPageResponse;
import com.matstar.feed.api.dto.RatingFeedResponse;
import com.matstar.feed.api.dto.RatingFeedRestaurantResponse;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.entity.RatingEntity;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.restaurant.entity.RestaurantEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneId;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RatingFeedQueryService {

    private static final ZoneId KOREA_ZONE_ID = ZoneId.of("Asia/Seoul");

    private final ProfileRepository profileRepository;
    private final RatingRepository ratingRepository;

    @Transactional(readOnly = true)
    public RatingFeedPageResponse getFeed(Long profileId, String cursor, int size) {
        loadProfile(profileId);
        RatingFeedCursor decodedCursor = cursor == null ? null : RatingFeedCursor.decode(cursor);

        List<RatingEntity> rows = loadFeedPage(profileId, decodedCursor, size);
        boolean hasNext = rows.size() > size;
        List<RatingEntity> pageRows = rows.subList(0, Math.min(rows.size(), size));
        List<RatingFeedResponse> items = pageRows.stream()
                .map(rating -> toResponse(profileId, rating))
                .toList();
        String nextCursor = hasNext
                ? new RatingFeedCursor(
                        pageRows.get(pageRows.size() - 1).getCreatedAt(),
                        pageRows.get(pageRows.size() - 1).getId()
                ).encode()
                : null;

        return new RatingFeedPageResponse(items, nextCursor, hasNext);
    }

    private List<RatingEntity> loadFeedPage(Long profileId, RatingFeedCursor cursor, int size) {
        PageRequest pageRequest = PageRequest.of(0, size + 1);
        if (cursor == null) {
            return ratingRepository.findVisibleFeedRatingsOrderByCreatedAtDescIdDesc(
                    profileId,
                    ProfileStatus.ACTIVE,
                    pageRequest
            );
        }
        return ratingRepository.findVisibleFeedRatingsBeforeCursorOrderByCreatedAtDescIdDesc(
                profileId,
                ProfileStatus.ACTIVE,
                cursor.createdAt(),
                cursor.ratingId(),
                pageRequest
        );
    }

    private RatingFeedResponse toResponse(Long profileId, RatingEntity rating) {
        RestaurantEntity restaurant = rating.getRestaurant();
        return new RatingFeedResponse(
                rating.getId(),
                rating.getProfile().getId().equals(profileId),
                new RatingFeedActorResponse(
                        rating.getProfile().getId(),
                        rating.getProfile().getNickname(),
                        rating.getProfile().getAvatarUrl()
                ),
                new RatingFeedRestaurantResponse(
                        restaurant.getId(),
                        restaurant.getName(),
                        restaurant.getCategory(),
                        restaurant.getLatitude(),
                        restaurant.getLongitude()
                ),
                rating.getScore(),
                rating.getReview(),
                rating.getVisitedAt().atZone(KOREA_ZONE_ID).toLocalDate(),
                rating.getCreatedAt(),
                rating.getUpdatedAt()
        );
    }

    private void loadProfile(Long profileId) {
        if (!profileRepository.existsById(profileId)) {
            throw new ApiException(GlobalErrorCode.NOT_FOUND);
        }
    }
}
