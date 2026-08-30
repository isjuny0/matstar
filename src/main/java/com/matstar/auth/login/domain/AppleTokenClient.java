package com.matstar.auth.login.domain;

public interface AppleTokenClient {

    String exchangeAuthorizationCode(String authorizationCode);

    void revokeRefreshToken(String refreshToken);
}
