package com.matstar.auth.api.dto;

import com.matstar.auth.domain.AuthProvider;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SocialLoginRequest(
        @NotNull AuthProvider provider,
        @NotBlank String externalToken,
        String nickname
) {
}
