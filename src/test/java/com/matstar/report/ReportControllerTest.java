package com.matstar.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.api.dto.SocialLoginRequest;
import com.matstar.auth.domain.AuthProvider;
import com.matstar.auth.repository.AuthIdentityRepository;
import com.matstar.auth.repository.ProfileRepository;
import com.matstar.auth.entity.ProfileEntity;
import com.matstar.friend.repository.FollowRepository;
import com.matstar.friend.repository.InviteLinkRepository;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.rating.entity.RatingEntity;
import com.matstar.rating.repository.RatingRepository;
import com.matstar.report.api.dto.ReportCreateRequest;
import com.matstar.report.domain.ReportTargetType;
import com.matstar.report.entity.ReportEntity;
import com.matstar.report.repository.ReportRepository;
import com.matstar.restaurant.entity.RestaurantEntity;
import com.matstar.restaurant.repository.RestaurantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("신고 컨트롤러")
class ReportControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ReportRepository reportRepository;

    @Autowired
    private RatingRepository ratingRepository;

    @Autowired
    private RestaurantRepository restaurantRepository;

    @Autowired
    private AuthIdentityRepository authIdentityRepository;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private FollowRepository followRepository;

    @Autowired
    private InviteLinkRepository inviteLinkRepository;

    @MockBean
    private JavaMailSender javaMailSender;

    @BeforeEach
    void setUp() {
        reportRepository.deleteAll();
        ratingRepository.deleteAll();
        followRepository.deleteAll();
        inviteLinkRepository.deleteAll();
        authIdentityRepository.deleteAll();
        profileRepository.deleteAll();
        restaurantRepository.deleteAll();
    }

    @Test
    @DisplayName("사용자를 신고하면 신고 대상 스냅샷이 저장된다")
    void createUserReportStoresTargetSnapshot() throws Exception {
        // given
        AuthSession reporter = loginAndGetSession("rating-report-reporter-user");
        AuthSession target = loginAndGetSession("rating-report-target-user");
        ReportCreateRequest request = new ReportCreateRequest(
                ReportTargetType.USER,
                target.profileId(),
                "불쾌한 사용자"
        );

        // when
        mockMvc.perform(post("/api/reports")
                        .header("Authorization", "Bearer " + reporter.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        assertThat(reportRepository.count()).isEqualTo(1);
        ReportEntity report = reportRepository.findAll().get(0);
        assertThat(report.getReporter().getId()).isEqualTo(reporter.profileId());
        assertThat(report.getTargetType()).isEqualTo(ReportTargetType.USER);
        assertThat(report.getStatus().name()).isEqualTo("PENDING");
        assertThat(report.getTargetSnapshot()).contains("\"targetType\":\"USER\"");
        assertThat(report.getTargetSnapshot()).contains("\"targetId\":" + target.profileId());
        assertThat(report.getTargetSnapshot()).contains(target.nickname());

        verify(javaMailSender, timeout(3000)).send(any(SimpleMailMessage.class));
    }

    @Test
    @DisplayName("평점을 신고하면 식당과 작성자 정보가 스냅샷에 저장된다")
    void createRatingReportStoresRestaurantSnapshot() throws Exception {
        // given
        AuthSession reporter = loginAndGetSession("rating-report-reporter-rating");
        AuthSession target = loginAndGetSession("rating-report-target-rating");
        RestaurantEntity restaurant = restaurantRepository.save(new RestaurantEntity(
                "KAKAO",
                "report-restaurant-1",
                "신고 대상 식당",
                "한식",
                "부산",
                35.1796,
                129.0756
        ));
        RatingEntity rating = ratingRepository.save(new RatingEntity(
                profileRepository.findById(target.profileId()).orElseThrow(),
                restaurant,
                BigDecimal.valueOf(4.5),
                "불쾌한 리뷰",
                Instant.now()
        ));
        ReportCreateRequest request = new ReportCreateRequest(
                ReportTargetType.RATING,
                rating.getId(),
                "부적절한 리뷰"
        );

        // when
        mockMvc.perform(post("/api/reports")
                        .header("Authorization", "Bearer " + reporter.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        assertThat(reportRepository.count()).isEqualTo(1);
        ReportEntity report = reportRepository.findAll().get(0);
        assertThat(report.getTargetType()).isEqualTo(ReportTargetType.RATING);
        assertThat(report.getTargetSnapshot()).contains("\"targetType\":\"RATING\"");
        assertThat(report.getTargetSnapshot()).contains("\"restaurantName\":\"신고 대상 식당\"");
        assertThat(report.getTargetSnapshot()).contains("\"authorNickname\":\"" + target.nickname() + "\"");
    }

    @Test
    @DisplayName("자기 자신은 신고할 수 없다")
    void createReportRejectsSelfTarget() throws Exception {
        // given
        AuthSession reporter = loginAndGetSession("rating-report-reporter-self");
        ReportCreateRequest request = new ReportCreateRequest(
                ReportTargetType.USER,
                reporter.profileId(),
                "자기 자신"
        );

        // when
        mockMvc.perform(post("/api/reports")
                        .header("Authorization", "Bearer " + reporter.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                // then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(GlobalErrorCode.BAD_REQUEST.getErrorCode()));

        assertThat(reportRepository.count()).isEqualTo(0);
    }

    @Test
    @DisplayName("같은 대상은 중복 신고할 수 없다")
    void createReportRejectsDuplicateTarget() throws Exception {
        // given
        AuthSession reporter = loginAndGetSession("rating-report-reporter-duplicate");
        AuthSession target = loginAndGetSession("rating-report-target-duplicate");
        ReportCreateRequest request = new ReportCreateRequest(
                ReportTargetType.USER,
                target.profileId(),
                "중복 신고"
        );

        // when
        mockMvc.perform(post("/api/reports")
                        .header("Authorization", "Bearer " + reporter.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        // then
        mockMvc.perform(post("/api/reports")
                        .header("Authorization", "Bearer " + reporter.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(GlobalErrorCode.CONFLICT.getErrorCode()));

        assertThat(reportRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("메일 발송이 실패해도 신고 저장은 성공한다")
    void createReportSucceedsWhenMailSendingFails() throws Exception {
        // given
        doThrow(new MailSendException("boom"))
                .when(javaMailSender)
                .send(any(SimpleMailMessage.class));

        AuthSession reporter = loginAndGetSession("rating-report-reporter-mail-fail");
        AuthSession target = loginAndGetSession("rating-report-target-mail-fail");
        ReportCreateRequest request = new ReportCreateRequest(
                ReportTargetType.USER,
                target.profileId(),
                "메일 실패"
        );

        // when
        mockMvc.perform(post("/api/reports")
                        .header("Authorization", "Bearer " + reporter.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                // then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        assertThat(reportRepository.count()).isEqualTo(1);
    }

    private AuthSession loginAndGetSession(String externalToken) throws Exception {
        SocialLoginRequest request = new SocialLoginRequest(AuthProvider.KAKAO, externalToken, null);

        String responseBody = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode content = objectMapper.readTree(responseBody).path("content");
        return new AuthSession(
                content.path("profile").path("id").asLong(),
                content.path("accessToken").asText(),
                content.path("profile").path("nickname").asText()
        );
    }

    private record AuthSession(Long profileId, String accessToken, String nickname) {
    }
}
