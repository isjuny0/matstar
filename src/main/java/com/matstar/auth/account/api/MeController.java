package com.matstar.auth.account.api;

import com.matstar.auth.profile.principal.ProfilePrincipal;
import com.matstar.auth.account.service.AccountDeletionService;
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

    private final AccountDeletionService accountDeletionService;

    @DeleteMapping("/me")
    public ResponseDto<Void> deleteAccount(@AuthenticationPrincipal ProfilePrincipal profilePrincipal) {
        accountDeletionService.deleteAccount(profilePrincipal.profileId());
        return ResponseDto.ofSuccess(SuccessMessage.DELETE_SUCCESS);
    }
}
