package com.matstar.auth.login.api;

import com.matstar.auth.login.dto.AuthLoginResponse;
import com.matstar.auth.token.dto.RefreshTokenRequest;
import com.matstar.auth.token.dto.TokenRefreshResponse;
import com.matstar.auth.login.dto.SocialLoginRequest;
import com.matstar.auth.login.service.AuthService;
import com.matstar.auth.token.service.RefreshTokenService;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final RefreshTokenService refreshTokenService;

    @PostMapping("/login")
    public ResponseDto<AuthLoginResponse> login(@Valid @RequestBody SocialLoginRequest request) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                authService.login(
                        request.provider(),
                        request.externalToken(),
                        request.appleDisplayName(),
                        request.appleAuthorizationCode()
                )
        );
    }

    @PostMapping("/refresh")
    public ResponseDto<TokenRefreshResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                refreshTokenService.refresh(request.refreshToken())
        );
    }

    @PostMapping("/logout")
    public ResponseDto<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
        refreshTokenService.revokeRefreshToken(request.refreshToken());
        return ResponseDto.ofSuccess(SuccessMessage.OPERATION_SUCCESS);
    }
}
