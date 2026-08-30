package com.matstar.auth.login.domain;

public interface AppleTokenClient {

    AppleTokenExchangeResult exchangeAuthorizationCode(String authorizationCode);

    void revokeRefreshToken(String refreshToken);
}
