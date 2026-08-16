package com.matstar.auth.admin.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.http.MediaType.TEXT_HTML;
import static org.springframework.http.MediaType.valueOf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("관리자 웹 화면")
class AdminWebControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("관리자 로그인 화면을 공개 셸로 제공한다")
    void getAdminPageReturnsPublicShell() throws Exception {
        // when / then
        mockMvc.perform(get("/admin"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(TEXT_HTML))
                .andExpect(content().string(containsString("맛스타 운영")))
                .andExpect(content().string(containsString("/admin/favicon.svg")))
                .andExpect(content().string(containsString("data-report-status=\"PENDING\"")))
                .andExpect(content().string(containsString("data-report-status=\"RESOLVED\"")))
                .andExpect(content().string(containsString("data-report-status=\"DISMISSED\"")))
                .andExpect(content().string(containsString("/admin/admin.js")));
    }

    @Test
    @DisplayName("관리자 웹 정적 리소스를 제공한다")
    void getAdminStaticAssets() throws Exception {
        // when / then
        mockMvc.perform(get("/admin/admin.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("CSRF_TOKEN_STORAGE_KEY")))
                .andExpect(content().string(containsString("function showError")))
                .andExpect(content().string(containsString("function hideError")))
                .andExpect(content().string(containsString("selectedReportStatus")))
                .andExpect(content().string(containsString("function selectReportStatus")))
                .andExpect(content().string(containsString("reportDetailRequestVersion")))
                .andExpect(content().string(containsString("function invalidateReportDetail")))
                .andExpect(content().string(containsString("resolvedByAdminId")))
                .andExpect(content().string(containsString("resolutionNote")));

        mockMvc.perform(get("/admin/admin.css"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("--accent")))
                .andExpect(content().string(containsString("[hidden] { display: none !important; }")))
                .andExpect(content().string(containsString(".report-status-tabs")));

        mockMvc.perform(get("/admin/favicon.svg"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(valueOf("image/svg+xml")));
    }
}
