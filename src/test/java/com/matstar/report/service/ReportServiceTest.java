package com.matstar.report.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.profile.entity.ProfileStatus;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.rating.entity.RatingEntity;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.report.api.dto.ReportCreateRequest;
import com.matstar.report.domain.ReportTargetType;
import com.matstar.report.entity.ReportEntity;
import com.matstar.report.repository.ReportRepository;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("신고 서비스")
class ReportServiceTest {

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private RatingRepository ratingRepository;

    @Mock
    private RestaurantRepository restaurantRepository;

    @Mock
    private ReportRepository reportRepository;

    @Mock
    private ApplicationEventPublisher applicationEventPublisher;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    private ReportService reportService;

    @Test
    @DisplayName("사용자 신고는 대상 프로필을 잠근 뒤 저장한다")
    void createUserReportLocksTargetProfileBeforeSaving() {
        // given
        ProfileEntity reporter = profile(1L, "신고자");
        ProfileEntity target = profile(2L, "대상자");
        ReportCreateRequest request = new ReportCreateRequest(ReportTargetType.USER, target.getId(), "신고 사유");
        when(profileRepository.findById(reporter.getId())).thenReturn(Optional.of(reporter));
        when(profileRepository.findByIdForUpdate(target.getId())).thenReturn(Optional.of(target));
        when(reportRepository.existsByReporterIdAndTargetTypeAndTargetId(reporter.getId(), ReportTargetType.USER, target.getId()))
                .thenReturn(false);
        when(reportRepository.saveAndFlush(any(ReportEntity.class))).thenAnswer(invocation -> {
            ReportEntity report = invocation.getArgument(0);
            ReflectionTestUtils.setField(report, "id", 10L);
            return report;
        });

        // when
        reportService.createReport(reporter.getId(), request);

        // then
        verify(profileRepository).findByIdForUpdate(target.getId());
        ReportEntity savedReport = captureSavedReport();
        assertThat(savedReport.getTargetSnapshot()).contains("\"nickname\":\"대상자\"");
    }

    @Test
    @DisplayName("평점 신고는 작성자 프로필을 잠근 뒤 저장한다")
    void createRatingReportLocksAuthorProfileBeforeSaving() {
        // given
        ProfileEntity reporter = profile(1L, "신고자");
        ProfileEntity author = profile(2L, "평점 작성자");
        RestaurantEntity restaurant = new RestaurantEntity(
                "KAKAO", "restaurant-1", "테스트 식당", "한식", "부산", 35.1, 129.1
        );
        ReflectionTestUtils.setField(restaurant, "id", 3L);
        RatingEntity rating = new RatingEntity(author, restaurant, BigDecimal.valueOf(4.5), "테스트 리뷰", Instant.now());
        ReflectionTestUtils.setField(rating, "id", 4L);
        ReportCreateRequest request = new ReportCreateRequest(ReportTargetType.RATING, rating.getId(), "신고 사유");
        when(profileRepository.findById(reporter.getId())).thenReturn(Optional.of(reporter));
        when(ratingRepository.findById(rating.getId())).thenReturn(Optional.of(rating));
        when(profileRepository.findByIdForUpdate(author.getId())).thenReturn(Optional.of(author));
        when(reportRepository.existsByReporterIdAndTargetTypeAndTargetId(reporter.getId(), ReportTargetType.RATING, rating.getId()))
                .thenReturn(false);
        when(reportRepository.saveAndFlush(any(ReportEntity.class))).thenAnswer(invocation -> {
            ReportEntity report = invocation.getArgument(0);
            ReflectionTestUtils.setField(report, "id", 10L);
            return report;
        });

        // when
        reportService.createReport(reporter.getId(), request);

        // then
        verify(profileRepository).findByIdForUpdate(author.getId());
        ReportEntity savedReport = captureSavedReport();
        assertThat(savedReport.getTargetSnapshot()).contains("\"authorProfileId\":2");
    }

    private ReportEntity captureSavedReport() {
        ArgumentCaptor<ReportEntity> captor = ArgumentCaptor.forClass(ReportEntity.class);
        verify(reportRepository).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    private ProfileEntity profile(Long id, String nickname) {
        ProfileEntity profile = new ProfileEntity(nickname, null, ProfileStatus.ACTIVE);
        ReflectionTestUtils.setField(profile, "id", id);
        return profile;
    }
}
