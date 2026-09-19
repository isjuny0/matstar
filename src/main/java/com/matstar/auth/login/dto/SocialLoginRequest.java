package com.matstar.auth.login.dto;

import com.matstar.auth.login.domain.AuthProvider;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SocialLoginRequest(
        @NotNull AuthProvider provider,
        @NotBlank String externalToken,
        @Size(max = 30) String appleDisplayName,
        @Size(max = 2048) String appleAuthorizationCode
) {

    public SocialLoginRequest(AuthProvider provider, String externalToken) {
        this(provider, externalToken, null, null);
    }

    public SocialLoginRequest(AuthProvider provider, String externalToken, String appleDisplayName) {
        this(provider, externalToken, appleDisplayName, null);
    }
}
