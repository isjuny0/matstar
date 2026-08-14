package com.matstar.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.login.dto.SocialLoginRequest;
import com.matstar.auth.profile.entity.ProfileStatus;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.report.api.dto.ReportCreateRequest;
import com.matstar.report.api.dto.ReportResolutionRequest;
import com.matstar.report.domain.ReportResolutionAction;
import com.matstar.report.domain.ReportTargetType;
import com.matstar.report.repository.ReportRepository;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import com.matstar.support.AdminTestSession;
import com.matstar.support.TestDatabaseCleaner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("관리자 신고 운영")
class AdminReportControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ReportRepository reportRepository;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private RestaurantRepository restaurantRepository;

    @Autowired
    private RatingRepository ratingRepository;

    @BeforeEach
    void setUp() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    @Test
    @DisplayName("관리자는 사용자 신고를 정지 조치와 함께 종료할 수 있다")
    void manageReportLifecycle() throws Exception {
        // given
        AuthSession reporter = login("rating-admin-report-reporter");
        AuthSession target = login("rating-admin-report-target");
        Long reportId = createReport(reporter.accessToken(), target.profileId());

        // when / then
        mockMvc.perform(get("/api/admin/reports").with(AdminTestSession.login(mockMvc, objectMapper)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(reportId));

        mockMvc.perform(patch("/api/admin/reports/{reportId}/resolve", reportId)
                        .with(AdminTestSession.login(mockMvc, objectMapper))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ReportResolutionRequest(
                                ReportResolutionAction.SUSPEND_PROFILE,
                                "검토 완료"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.status").value("RESOLVED"))
                .andExpect(jsonPath("$.content.resolutionNote").value("검토 완료"))
                .andExpect(jsonPath("$.content.resolvedByAdminId").isNumber());

        assertThat(profileRepository.findById(target.profileId()))
                .hasValueSatisfying(profile -> assertThat(profile.getStatus()).isEqualTo(ProfileStatus.SUSPENDED));

        mockMvc.perform(get("/api/admin/reports").with(AdminTestSession.login(mockMvc, objectMapper)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());

        mockMvc.perform(get("/api/admin/reports")
                        .param("status", "RESOLVED")
                        .with(AdminTestSession.login(mockMvc, objectMapper)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(reportId))
                .andExpect(jsonPath("$.content[0].status").value("RESOLVED"));

        mockMvc.perform(patch("/api/admin/reports/{reportId}/resolve", reportId)
                        .with(AdminTestSession.login(mockMvc, objectMapper))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ReportResolutionRequest(
                                ReportResolutionAction.SUSPEND_PROFILE,
                                null
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.status").value("RESOLVED"));
    }

    @Test
    @DisplayName("종료된 신고 재요청은 대상에 추가 조치를 수행하지 않는다")
    void resolveReportSkipsActionWhenReportIsAlreadyCompleted() throws Exception {
        // given
        AuthSession reporter = login("rating-admin-dismissed-reporter");
        AuthSession target = login("rating-admin-dismissed-target");
        Long reportId = createReport(reporter.accessToken(), target.profileId());

        mockMvc.perform(patch("/api/admin/reports/{reportId}/resolve", reportId)
                        .with(AdminTestSession.login(mockMvc, objectMapper))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ReportResolutionRequest(
                                ReportResolutionAction.DISMISS,
                                "조치 대상 아님"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.status").value("DISMISSED"));

        // when / then
        mockMvc.perform(patch("/api/admin/reports/{reportId}/resolve", reportId)
                        .with(AdminTestSession.login(mockMvc, objectMapper))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ReportResolutionRequest(
                                ReportResolutionAction.SUSPEND_PROFILE,
                                "뒤늦은 조치"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.status").value("DISMISSED"))
                .andExpect(jsonPath("$.content.resolutionNote").value("조치 대상 아님"));

        assertThat(profileRepository.findById(target.profileId()))
                .hasValueSatisfying(profile -> assertThat(profile.getStatus()).isEqualTo(ProfileStatus.ACTIVE));
    }

    @Test
    @DisplayName("관리자는 평점 신고를 삭제 조치와 함께 종료할 수 있다")
    void resolveRatingReportDeletesRating() throws Exception {
        // given
        AuthSession reporter = login("rating-admin-rating-reporter");
        AuthSession target = login("rating-admin-rating-target");
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "admin-report-rating-restaurant",
                "신고 평점 식당",
                "음식점 > 한식",
                "서울특별시 중구 세종대로 110",
                37.5665,
                126.9780
        ));
        Long ratingId = createRating(target.accessToken(), restaurant.getId());
        Long reportId = createReport(reporter.accessToken(), ReportTargetType.RATING, ratingId);

        // when / then
        mockMvc.perform(patch("/api/admin/reports/{reportId}/resolve", reportId)
                        .with(AdminTestSession.login(mockMvc, objectMapper))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ReportResolutionRequest(
                                ReportResolutionAction.DELETE_RATING,
                                "운영 정책 위반 평점 삭제"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.status").value("RESOLVED"));

        assertThat(ratingRepository.findById(ratingId)).isEmpty();
    }

    private AuthSession login(String externalToken) throws Exception {
        String responseBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SocialLoginRequest(AuthProvider.KAKAO, externalToken))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode content = objectMapper.readTree(responseBody).path("content");
        return new AuthSession(content.path("profile").path("id").asLong(), content.path("accessToken").asText());
    }

    private Long createReport(String accessToken, Long targetId) throws Exception {
        return createReport(accessToken, ReportTargetType.USER, targetId);
    }

    private Long createReport(String accessToken, ReportTargetType targetType, Long targetId) throws Exception {
        mockMvc.perform(post("/api/reports")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ReportCreateRequest(targetType, targetId, "신고 사유"))))
                .andExpect(status().isOk());
        return reportRepository.findAll().get(0).getId();
    }

    private Long createRating(String accessToken, Long restaurantId) throws Exception {
        String responseBody = mockMvc.perform(post("/api/ratings")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", "rating-admin-report-key-" + restaurantId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "restaurantId": %d,
                                  "score": 4.0,
                                  "review": "신고 대상 평점"
                                }
                                """.formatted(restaurantId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(responseBody).path("content").path("id").asLong();
    }

    private record AuthSession(Long profileId, String accessToken) {
    }
}
