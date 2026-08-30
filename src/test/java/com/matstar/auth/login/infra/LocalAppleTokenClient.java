package com.matstar.auth.login.infra;

import com.matstar.auth.login.domain.AppleTokenClient;
import com.matstar.auth.login.domain.AppleTokenExchangeResult;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@Profile("test")
public class LocalAppleTokenClient implements AppleTokenClient {

    private final List<String> revokedRefreshTokens = new ArrayList<>();

    @Override
    public AppleTokenExchangeResult exchangeAuthorizationCode(String authorizationCode) {
        if (authorizationCode == null || !authorizationCode.startsWith("apple-code-")) {
            throw new IllegalArgumentException("Invalid test Apple authorization code");
        }
        String subject = authorizationCode.substring("apple-code-".length());
        return new AppleTokenExchangeResult("apple-refresh-" + subject, "apple-token-" + subject);
    }

    @Override
    public void revokeRefreshToken(String refreshToken) {
        revokedRefreshTokens.add(refreshToken);
    }

    public List<String> revokedRefreshTokens() {
        return List.copyOf(revokedRefreshTokens);
    }

    public void clear() {
        revokedRefreshTokens.clear();
    }
}
