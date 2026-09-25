package com.matstar.auth.account.api;

import com.matstar.auth.profile.principal.ProfilePrincipal;
import com.matstar.auth.account.service.AccountDeletionCoordinator;
import com.matstar.auth.account.api.dto.AccountDeletionResponse;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class MeController {

    private final AccountDeletionCoordinator accountDeletionCoordinator;

    @DeleteMapping("/me")
    public ResponseDto<AccountDeletionResponse> deleteAccount(@AuthenticationPrincipal ProfilePrincipal profilePrincipal) {
        return ResponseDto.ofSuccess(SuccessMessage.DELETE_SUCCESS,
                accountDeletionCoordinator.deleteAccount(profilePrincipal.profileId()));
    }
}
