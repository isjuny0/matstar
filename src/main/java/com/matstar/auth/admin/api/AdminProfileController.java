package com.matstar.auth.admin.api;

import com.matstar.auth.admin.service.AdminProfileService;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/profiles")
@RequiredArgsConstructor
public class AdminProfileController {

    private final AdminProfileService adminProfileService;

    @PatchMapping("/{profileId}/suspend")
    public ResponseDto<Void> suspendProfile(
            @Positive @PathVariable Long profileId
    ) {
        adminProfileService.suspendProfile(profileId);
        return ResponseDto.ofSuccess(SuccessMessage.UPDATE_SUCCESS);
    }

    @PatchMapping("/{profileId}/activate")
    public ResponseDto<Void> activateProfile(
            @Positive @PathVariable Long profileId
    ) {
        adminProfileService.activateProfile(profileId);
        return ResponseDto.ofSuccess(SuccessMessage.UPDATE_SUCCESS);
    }
}
