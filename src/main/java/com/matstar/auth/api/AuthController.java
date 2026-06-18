package com.matstar.auth.api;

import com.matstar.auth.api.dto.AuthLoginResponse;
import com.matstar.auth.api.dto.SocialLoginRequest;
import com.matstar.auth.service.AuthService;
import com.matstar.global.dto.ResponseDto;
import com.matstar.global.dto.SuccessMessage;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ResponseDto<AuthLoginResponse> login(@Valid @RequestBody SocialLoginRequest request) {
        return ResponseDto.ofSuccess(
                SuccessMessage.OPERATION_SUCCESS,
                authService.login(request.provider(), request.externalToken())
        );
    }
}
