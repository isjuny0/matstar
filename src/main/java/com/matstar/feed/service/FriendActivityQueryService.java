package com.matstar.feed.service;

import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.profile.entity.ProfileStatus;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.feed.api.dto.FriendActivityPageResponse;
import com.matstar.feed.api.dto.FriendActivityProfileResponse;
import com.matstar.feed.api.dto.FriendActivityResponse;
import com.matstar.feed.api.dto.FriendActivityRestaurantResponse;
import com.matstar.feed.entity.FriendActivityEntity;
import com.matstar.feed.repository.FriendActivityRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.entity.RatingEntity;
import com.matstar.restaurant.entity.RestaurantEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class FriendActivityQueryService {

    private final ProfileRepository profileRepository;
    private final FriendActivityRepository friendActivityRepository;

    @Transactional(readOnly = true)
    public FriendActivityPageResponse getFriendActivities(Long profileId, Long cursor, int limit) {
        loadProfile(profileId);

        List<FriendActivityEntity> rows = friendActivityRepository.findVisibleByProfileIdBeforeCursorOrderByIdDesc(
                profileId,
                cursor,
                ProfileStatus.ACTIVE,
                PageRequest.of(0, limit + 1)
        );
        boolean hasNext = rows.size() > limit;
        List<FriendActivityEntity> pageRows = rows.subList(0, Math.min(rows.size(), limit));
        List<FriendActivityResponse> items = pageRows.stream()
                .map(this::toResponse)
                .toList();
        Long nextCursor = hasNext ? pageRows.get(pageRows.size() - 1).getId() : null;

        return new FriendActivityPageResponse(items, nextCursor, hasNext);
    }

    private FriendActivityResponse toResponse(FriendActivityEntity activity) {
        RatingEntity rating = activity.getRating();
        return new FriendActivityResponse(
                activity.getId(),
                activity.getType(),
                toActorResponse(activity.getActorProfile()),
                rating == null ? null : toRestaurantResponse(rating.getRestaurant()),
                rating == null ? null : rating.getScore(),
                rating == null ? null : rating.getReview(),
                activity.getCreatedAt()
        );
    }

    private FriendActivityProfileResponse toActorResponse(ProfileEntity profile) {
        return new FriendActivityProfileResponse(profile.getId(), profile.getNickname(), profile.getAvatarUrl());
    }

    private FriendActivityRestaurantResponse toRestaurantResponse(RestaurantEntity restaurant) {
        return new FriendActivityRestaurantResponse(
                restaurant.getId(),
                restaurant.getName(),
                restaurant.getCategory(),
                restaurant.getLatitude(),
                restaurant.getLongitude()
        );
    }

    private void loadProfile(Long profileId) {
        profileRepository.findById(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }
}
