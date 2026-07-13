package com.matstar.report.domain;

import java.time.Instant;

public record ReportCreatedEvent(
        Long reportId,
        Long reporterId,
        String reporterNickname,
        ReportTargetType targetType,
        Long targetId,
        String reason,
        String targetSnapshot,
        Instant createdAt
) {
}
