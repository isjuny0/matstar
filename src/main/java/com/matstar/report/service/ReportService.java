package com.matstar.report.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.entity.RatingEntity;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.report.api.dto.ReportCreateRequest;
import com.matstar.report.domain.ReportCreatedEvent;
import com.matstar.report.domain.ReportTargetType;
import com.matstar.report.entity.ReportEntity;
import com.matstar.report.repository.ReportRepository;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import org.springframework.context.ApplicationEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ReportService {

    private final ProfileRepository profileRepository;
    private final RatingRepository ratingRepository;
    private final RestaurantRepository restaurantRepository;
    private final ReportRepository reportRepository;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final ObjectMapper objectMapper;

    @Transactional
    public void createReport(Long reporterId, ReportCreateRequest request) {
        validateRequest(reporterId, request);

        ProfileEntity reporter = loadReporter(reporterId);
        if (reportRepository.existsByReporterIdAndTargetTypeAndTargetId(reporterId, request.targetType(), request.targetId())) {
            throw new ApiException(GlobalErrorCode.CONFLICT);
        }
        ReportEntity report = new ReportEntity(
                reporter,
                request.targetType(),
                request.targetId(),
                normalizeReason(request.reason()),
                buildTargetSnapshot(reporterId, request)
        );
        try {
            ReportEntity savedReport = reportRepository.saveAndFlush(report);
            applicationEventPublisher.publishEvent(new ReportCreatedEvent(
                    savedReport.getId(),
                    reporter.getId(),
                    reporter.getNickname(),
                    savedReport.getTargetType(),
                    savedReport.getTargetId(),
                    savedReport.getReason(),
                    savedReport.getTargetSnapshot(),
                    savedReport.getCreatedAt()
            ));
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(GlobalErrorCode.CONFLICT);
        }
    }

    private void validateRequest(Long reporterId, ReportCreateRequest request) {
        if (reporterId == null) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
        if (request == null) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
        if (request.targetType() == null || request.targetId() == null) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
        if (!StringUtils.hasText(request.reason())) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
    }

    private ProfileEntity loadReporter(Long reporterId) {
        return profileRepository.findById(reporterId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

    private String buildTargetSnapshot(Long reporterId, ReportCreateRequest request) {
        return switch (request.targetType()) {
            case USER -> buildUserSnapshot(reporterId, request.targetId());
            case RATING -> buildRatingSnapshot(reporterId, request.targetId());
        };
    }

    private String buildUserSnapshot(Long reporterId, Long targetId) {
        if (reporterId.equals(targetId)) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }

        ProfileEntity targetProfile = profileRepository.findById(targetId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("targetType", ReportTargetType.USER.name());
        snapshot.put("targetId", targetProfile.getId());
        snapshot.put("nickname", targetProfile.getNickname());
        snapshot.put("avatarUrl", targetProfile.getAvatarUrl());
        return toJson(snapshot);
    }

    private String buildRatingSnapshot(Long reporterId, Long targetId) {
        RatingEntity rating = ratingRepository.findById(targetId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
        if (rating.getProfile().getId().equals(reporterId)) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }

        RestaurantEntity restaurant = rating.getRestaurant();
        ProfileEntity profile = rating.getProfile();
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("targetType", ReportTargetType.RATING.name());
        snapshot.put("targetId", rating.getId());
        snapshot.put("restaurantId", restaurant.getId());
        snapshot.put("restaurantName", restaurant.getName());
        snapshot.put("restaurantCategory", restaurant.getCategory());
        snapshot.put("authorProfileId", profile.getId());
        snapshot.put("authorNickname", profile.getNickname());
        snapshot.put("score", rating.getScore());
        snapshot.put("review", rating.getReview());
        return toJson(snapshot);
    }

    private String normalizeReason(String reason) {
        if (reason == null) {
            return null;
        }
        return reason.trim();
    }

    private String toJson(Map<String, Object> value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
    }
}
