package com.matstar.auth.login.domain;

public record AppleTokenExchangeResult(
        String refreshToken,
        String identityToken
) {
}
