package com.matstar.friend.api;

import com.matstar.auth.domain.AuthenticatedProfile;
import com.matstar.friend.api.dto.BlockedProfileResponse;
import com.matstar.friend.service.BlockService;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/blocks")
@Validated
@RequiredArgsConstructor
public class BlockController {

    private final BlockService blockService;

    @GetMapping
    public ResponseDto<List<BlockedProfileResponse>> getBlockedProfiles(
            @AuthenticationPrincipal AuthenticatedProfile authenticatedProfile
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                blockService.getBlockedProfiles(authenticatedProfile.profileId())
        );
    }

    @PostMapping("/{userId}")
    public ResponseDto<Void> blockUser(
            @AuthenticationPrincipal AuthenticatedProfile authenticatedProfile,
            @Positive @PathVariable Long userId
    ) {
        blockService.blockUser(authenticatedProfile.profileId(), userId);
        return ResponseDto.ofSuccess(SuccessMessage.CREATE_SUCCESS);
    }

    @DeleteMapping("/{userId}")
    public ResponseDto<Void> unblockUser(
            @AuthenticationPrincipal AuthenticatedProfile authenticatedProfile,
            @Positive @PathVariable Long userId
    ) {
        blockService.unblockUser(authenticatedProfile.profileId(), userId);
        return ResponseDto.ofSuccess(SuccessMessage.DELETE_SUCCESS);
    }
}
