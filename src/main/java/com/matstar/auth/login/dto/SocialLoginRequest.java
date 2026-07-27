package com.matstar.auth.login.dto;

import com.matstar.auth.login.domain.AuthProvider;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SocialLoginRequest(
        @NotNull AuthProvider provider,
        @NotBlank String externalToken
) {
}
