package com.matstar.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.login.dto.SocialLoginRequest;
import com.matstar.report.api.dto.ReportCreateRequest;
import com.matstar.report.api.dto.ReportStatusUpdateRequest;
import com.matstar.report.domain.ReportStatus;
import com.matstar.report.domain.ReportTargetType;
import com.matstar.report.repository.ReportRepository;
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

    @BeforeEach
    void setUp() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    @Test
    @DisplayName("관리자는 신고를 조회하고 종료 처리할 수 있다")
    void manageReportLifecycle() throws Exception {
        // given
        AuthSession reporter = login("rating-admin-report-reporter");
        AuthSession target = login("rating-admin-report-target");
        Long reportId = createReport(reporter.accessToken(), target.profileId());

        // when / then
        mockMvc.perform(get("/api/admin/reports").with(AdminTestSession.login(mockMvc, objectMapper)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(reportId));

        mockMvc.perform(patch("/api/admin/reports/{reportId}/status", reportId)
                        .with(AdminTestSession.login(mockMvc, objectMapper))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ReportStatusUpdateRequest(ReportStatus.RESOLVED, "검토 완료"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.status").value("RESOLVED"))
                .andExpect(jsonPath("$.content.resolutionNote").value("검토 완료"))
                .andExpect(jsonPath("$.content.resolvedByAdminId").isNumber());

        mockMvc.perform(get("/api/admin/reports").with(AdminTestSession.login(mockMvc, objectMapper)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());

        mockMvc.perform(get("/api/admin/reports")
                        .param("status", "RESOLVED")
                        .with(AdminTestSession.login(mockMvc, objectMapper)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(reportId))
                .andExpect(jsonPath("$.content[0].status").value("RESOLVED"));

        mockMvc.perform(patch("/api/admin/reports/{reportId}/status", reportId)
                        .with(AdminTestSession.login(mockMvc, objectMapper))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ReportStatusUpdateRequest(ReportStatus.DISMISSED, null))))
                .andExpect(status().isConflict());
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
        mockMvc.perform(post("/api/reports")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ReportCreateRequest(ReportTargetType.USER, targetId, "신고 사유"))))
                .andExpect(status().isOk());
        return reportRepository.findAll().get(0).getId();
    }

    private record AuthSession(Long profileId, String accessToken) {
    }
}
