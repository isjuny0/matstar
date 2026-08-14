package com.matstar.report.domain;

import java.time.Instant;

public record ReportCreatedEvent(
        Long reportId,
        Instant createdAt
) {
}
