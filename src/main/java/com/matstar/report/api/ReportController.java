package com.matstar.report.api;

import com.matstar.auth.domain.AuthenticatedProfile;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import com.matstar.report.api.dto.ReportCreateRequest;
import com.matstar.report.service.ReportService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
@Validated
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @PostMapping
    public ResponseDto<Void> createReport(
            @AuthenticationPrincipal AuthenticatedProfile authenticatedProfile,
            @Valid @RequestBody ReportCreateRequest request
    ) {
        reportService.createReport(authenticatedProfile.profileId(), request);
        return ResponseDto.ofSuccess(SuccessMessage.CREATE_SUCCESS);
    }
}
