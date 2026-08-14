package com.matstar.report.api.dto;

import com.matstar.report.domain.ReportStatus;
import com.matstar.report.domain.ReportTargetType;

import java.time.Instant;

public record AdminReportDetailResponse(
        Long id,
        Long reporterProfileId,
        String reporterNickname,
        ReportTargetType targetType,
        Long targetId,
        String reason,
        ReportStatus status,
        String targetSnapshot,
        Instant createdAt,
        Instant resolvedAt,
        Long resolvedByAdminId,
        String resolutionNote
) {
}
