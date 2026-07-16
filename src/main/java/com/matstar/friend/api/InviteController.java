package com.matstar.friend.api;

import com.matstar.auth.domain.AuthenticatedProfile;
import com.matstar.friend.api.dto.InviteLinkResponse;
import com.matstar.friend.service.FriendConnectionService;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/invites")
@Validated
@RequiredArgsConstructor
public class InviteController {

    private final FriendConnectionService friendConnectionService;

    @PostMapping
    public ResponseDto<InviteLinkResponse> createInviteLink(
            @AuthenticationPrincipal AuthenticatedProfile authenticatedProfile
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.CREATE_SUCCESS,
                friendConnectionService.createInviteLink(authenticatedProfile.profileId())
        );
    }

    @PostMapping("/{token}/accept")
    public ResponseDto<Void> acceptInviteLink(
            @AuthenticationPrincipal AuthenticatedProfile authenticatedProfile,
            @NotBlank @PathVariable String token
    ) {
        friendConnectionService.acceptInviteLink(authenticatedProfile.profileId(), token);
        return ResponseDto.ofSuccess(SuccessMessage.OPERATION_SUCCESS);
    }

    @DeleteMapping("/{token}")
    public ResponseDto<Void> revokeInviteLink(
            @AuthenticationPrincipal AuthenticatedProfile authenticatedProfile,
            @NotBlank @PathVariable String token
    ) {
        friendConnectionService.revokeInviteLink(authenticatedProfile.profileId(), token);
        return ResponseDto.ofSuccess(SuccessMessage.DELETE_SUCCESS);
    }
}
