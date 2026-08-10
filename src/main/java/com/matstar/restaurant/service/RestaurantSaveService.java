package com.matstar.restaurant.service;

import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.restaurant.api.dto.RestaurantSavePageResponse;
import com.matstar.restaurant.api.dto.RestaurantSaveResponse;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.entity.RestaurantSaveEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import com.matstar.restaurant.repository.RestaurantSaveRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class RestaurantSaveService {

    private final ProfileRepository profileRepository;
    private final RestaurantRepository restaurantRepository;
    private final RestaurantSaveRepository restaurantSaveRepository;

    @Transactional
    public void save(Long profileId, Long restaurantId) {
        ProfileEntity profile = loadProfileForUpdate(profileId);
        RestaurantEntity restaurant = loadRestaurant(restaurantId);

        if (restaurantSaveRepository.existsByProfileIdAndRestaurantId(profileId, restaurantId)) {
            return;
        }

        restaurantSaveRepository.save(new RestaurantSaveEntity(profile, restaurant));
    }

    @Transactional
    public void delete(Long profileId, Long restaurantId) {
        loadProfileForUpdate(profileId);
        restaurantSaveRepository.deleteByProfileIdAndRestaurantId(profileId, restaurantId);
    }

    @Transactional(readOnly = true)
    public RestaurantSavePageResponse getSavedRestaurants(Long profileId, Long cursor, int limit) {
        loadProfile(profileId);
        validateLimit(limit);

        List<RestaurantSaveEntity> rows = restaurantSaveRepository.findByProfileIdBeforeCursorOrderByIdDesc(
                profileId,
                cursor,
                PageRequest.of(0, limit + 1)
        );
        boolean hasNext = rows.size() > limit;
        List<RestaurantSaveEntity> pageRows = rows.subList(0, Math.min(rows.size(), limit));
        List<RestaurantSaveResponse> items = pageRows.stream()
                .map(this::toResponse)
                .toList();
        Long nextCursor = hasNext ? pageRows.get(pageRows.size() - 1).getId() : null;

        return new RestaurantSavePageResponse(items, nextCursor, hasNext);
    }

    private RestaurantSaveResponse toResponse(RestaurantSaveEntity restaurantSave) {
        RestaurantEntity restaurant = restaurantSave.getRestaurant();
        return new RestaurantSaveResponse(
                restaurant.getId(),
                restaurant.getName(),
                restaurant.getCategory(),
                restaurant.getAddress(),
                restaurant.getLatitude(),
                restaurant.getLongitude(),
                restaurantSave.getCreatedAt()
        );
    }

    private ProfileEntity loadProfileForUpdate(Long profileId) {
        return profileRepository.findByIdForUpdate(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

    private ProfileEntity loadProfile(Long profileId) {
        return profileRepository.findById(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

    private RestaurantEntity loadRestaurant(Long restaurantId) {
        return restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

    private void validateLimit(int limit) {
        if (limit <= 0) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }
}
