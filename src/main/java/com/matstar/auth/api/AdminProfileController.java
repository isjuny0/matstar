package com.matstar.auth.api;

import com.matstar.auth.service.AdminProfileService;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/profiles")
@RequiredArgsConstructor
public class AdminProfileController {

    private static final String ADMIN_TOKEN_HEADER = "X-Admin-Token";

    private final AdminProfileService adminProfileService;

    @PatchMapping("/{profileId}/suspend")
    public ResponseDto<Void> suspendProfile(
            @RequestHeader(value = ADMIN_TOKEN_HEADER, required = false) String adminToken,
            @Positive @PathVariable Long profileId
    ) {
        adminProfileService.suspendProfile(adminToken, profileId);
        return ResponseDto.ofSuccess(SuccessMessage.UPDATE_SUCCESS);
    }

    @PatchMapping("/{profileId}/activate")
    public ResponseDto<Void> activateProfile(
            @RequestHeader(value = ADMIN_TOKEN_HEADER, required = false) String adminToken,
            @Positive @PathVariable Long profileId
    ) {
        adminProfileService.activateProfile(adminToken, profileId);
        return ResponseDto.ofSuccess(SuccessMessage.UPDATE_SUCCESS);
    }
}
