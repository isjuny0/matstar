package com.matstar.report.api.dto;

import com.matstar.report.domain.ReportStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReportStatusUpdateRequest(
        @NotNull ReportStatus status,
        @Size(max = 500) String resolutionNote
) {
}
