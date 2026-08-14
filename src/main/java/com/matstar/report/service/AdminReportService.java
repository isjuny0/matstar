package com.matstar.report.service;

import com.matstar.auth.admin.entity.AdminUserEntity;
import com.matstar.auth.admin.repository.AdminUserRepository;
import com.matstar.auth.admin.service.AdminProfileService;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import com.matstar.report.api.dto.AdminReportDetailResponse;
import com.matstar.report.api.dto.AdminReportResponse;
import com.matstar.report.api.dto.ReportResolutionRequest;
import com.matstar.report.domain.ReportResolutionAction;
import com.matstar.report.domain.ReportStatus;
import com.matstar.report.domain.ReportTargetType;
import com.matstar.report.entity.ReportEntity;
import com.matstar.report.repository.ReportRepository;
import com.matstar.rating.service.AdminRatingService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminReportService {

    private static final int MAX_LIMIT = 50;

    private final ReportRepository reportRepository;
    private final AdminUserRepository adminUserRepository;
    private final AdminProfileService adminProfileService;
    private final AdminRatingService adminRatingService;

    @Transactional(readOnly = true)
    public List<AdminReportResponse> getReports(ReportStatus status, int limit) {
        PageRequest pageable = PageRequest.of(0, Math.min(limit, MAX_LIMIT));
        List<ReportEntity> reports = reportRepository.findByStatusOrderByCreatedAtAscIdAsc(status, pageable);
        return reports.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public AdminReportDetailResponse getReport(Long reportId) {
        return toDetailResponse(loadReport(reportId));
    }

    @Transactional
    public AdminReportDetailResponse resolveReport(Long adminUserId, Long reportId, ReportResolutionRequest request) {
        ReportEntity report = loadReportForUpdate(reportId);
        if (report.getStatus() != ReportStatus.PENDING) {
            return toDetailResponse(report);
        }

        try {
            AdminUserEntity adminUser = adminUserRepository.findById(adminUserId)
                    .orElseThrow(() -> new ApiException(GlobalErrorCode.UNAUTHORIZED));
            applyResolutionAction(report, request.action());
            report.resolve(
                    resolveStatus(request.action()),
                    adminUser,
                    normalizeResolutionNote(request.resolutionNote()),
                    Instant.now()
            );
        } catch (IllegalArgumentException ex) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
        return toDetailResponse(report);
    }

    private ReportEntity loadReport(Long reportId) {
        return reportRepository.findById(reportId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

    private ReportEntity loadReportForUpdate(Long reportId) {
        return reportRepository.findByIdForUpdate(reportId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.NOT_FOUND));
    }

    private String normalizeResolutionNote(String resolutionNote) {
        return StringUtils.hasText(resolutionNote) ? resolutionNote.trim() : null;
    }

    private void applyResolutionAction(ReportEntity report, ReportResolutionAction action) {
        switch (action) {
            case SUSPEND_PROFILE -> {
                validateTargetType(report, ReportTargetType.USER);
                adminProfileService.suspendProfile(report.getTargetId());
            }
            case DELETE_RATING -> {
                validateTargetType(report, ReportTargetType.RATING);
                adminRatingService.deleteRating(report.getTargetId());
            }
            case DISMISS -> {
                // No target action is needed when the report is dismissed.
            }
        }
    }

    private ReportStatus resolveStatus(ReportResolutionAction action) {
        return action == ReportResolutionAction.DISMISS ? ReportStatus.DISMISSED : ReportStatus.RESOLVED;
    }

    private void validateTargetType(ReportEntity report, ReportTargetType expectedTargetType) {
        if (report.getTargetType() != expectedTargetType) {
            throw new IllegalArgumentException("신고 대상과 조치가 일치하지 않습니다.");
        }
    }

    private AdminReportResponse toResponse(ReportEntity report) {
        return new AdminReportResponse(
                report.getId(), report.getReporter().getId(), report.getReporter().getNickname(), report.getTargetType(),
                report.getTargetId(), report.getReason(), report.getStatus(), report.getCreatedAt()
        );
    }

    private AdminReportDetailResponse toDetailResponse(ReportEntity report) {
        return new AdminReportDetailResponse(
                report.getId(), report.getReporter().getId(), report.getReporter().getNickname(), report.getTargetType(),
                report.getTargetId(), report.getReason(), report.getStatus(), report.getTargetSnapshot(), report.getCreatedAt(),
                report.getResolvedAt(), report.getResolvedByAdmin() == null ? null : report.getResolvedByAdmin().getId(),
                report.getResolutionNote()
        );
    }
}
