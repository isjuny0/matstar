package com.matstar.friend.api;

import com.matstar.auth.profile.principal.ProfilePrincipal;
import com.matstar.friend.api.dto.InviteAcceptanceResponse;
import com.matstar.friend.api.dto.InviteLinkResponse;
import com.matstar.friend.service.InviteLinkService;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/invites")
@Validated
@RequiredArgsConstructor
public class InviteController {

    private final InviteLinkService inviteLinkService;

    @PostMapping
    public ResponseDto<InviteLinkResponse> createInviteLink(
            @AuthenticationPrincipal ProfilePrincipal profilePrincipal
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.CREATE_SUCCESS,
                inviteLinkService.createInviteLink(profilePrincipal.profileId())
        );
    }

    @GetMapping("/current")
    public ResponseDto<InviteLinkResponse> getCurrentInviteLink(
            @AuthenticationPrincipal ProfilePrincipal profilePrincipal
    ) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                inviteLinkService.getCurrentInviteLink(profilePrincipal.profileId())
        );
    }

    @PostMapping("/{token}/accept")
    public ResponseDto<InviteAcceptanceResponse> acceptInviteLink(
            @AuthenticationPrincipal ProfilePrincipal profilePrincipal,
            @NotBlank @PathVariable String token
    ) {
        boolean newlyConnected = inviteLinkService.acceptInviteLink(profilePrincipal.profileId(), token);
        return ResponseDto.ofSuccess(SuccessMessage.OPERATION_SUCCESS, new InviteAcceptanceResponse(newlyConnected));
    }

    @DeleteMapping("/{token}")
    public ResponseDto<Void> revokeInviteLink(
            @AuthenticationPrincipal ProfilePrincipal profilePrincipal,
            @NotBlank @PathVariable String token
    ) {
        inviteLinkService.revokeInviteLink(profilePrincipal.profileId(), token);
        return ResponseDto.ofSuccess(SuccessMessage.DELETE_SUCCESS);
    }
}
