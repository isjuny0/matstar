package com.matstar.report.api;

import com.matstar.auth.admin.domain.AdminPrincipal;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import com.matstar.report.api.dto.AdminReportDetailResponse;
import com.matstar.report.api.dto.AdminReportResponse;
import com.matstar.report.api.dto.ReportStatusUpdateRequest;
import com.matstar.report.domain.ReportStatus;
import com.matstar.report.service.AdminReportService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/reports")
@Validated
@RequiredArgsConstructor
public class AdminReportController {

    private final AdminReportService adminReportService;

    @GetMapping
    public ResponseDto<List<AdminReportResponse>> getReports(
            @RequestParam(defaultValue = "PENDING") ReportStatus status,
            @RequestParam(defaultValue = "20") @Positive int limit
    ) {
        return ResponseDto.ofSuccess(SuccessMessage.OPERATION_SUCCESS, adminReportService.getReports(status, limit));
    }

    @GetMapping("/{reportId}")
    public ResponseDto<AdminReportDetailResponse> getReport(@Positive @PathVariable Long reportId) {
        return ResponseDto.ofSuccess(SuccessMessage.OPERATION_SUCCESS, adminReportService.getReport(reportId));
    }

    @PatchMapping("/{reportId}/status")
    public ResponseDto<AdminReportDetailResponse> updateStatus(
            @AuthenticationPrincipal AdminPrincipal principal,
            @Positive @PathVariable Long reportId,
            @Valid @RequestBody ReportStatusUpdateRequest request
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.UPDATE_SUCCESS,
                adminReportService.updateStatus(principal.adminUserId(), reportId, request)
        );
    }
}
