package com.matstar.report.api.dto;

import com.matstar.report.domain.ReportResolutionAction;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReportResolutionRequest(
        @NotNull ReportResolutionAction action,
        @Size(max = 500) String resolutionNote
) {
}
