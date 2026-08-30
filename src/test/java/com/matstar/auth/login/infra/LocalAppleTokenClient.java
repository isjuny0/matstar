package com.matstar.auth.login.infra;

import com.matstar.auth.login.domain.AppleTokenClient;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@Profile("test")
public class LocalAppleTokenClient implements AppleTokenClient {

    private final List<String> revokedRefreshTokens = new ArrayList<>();

    @Override
    public String exchangeAuthorizationCode(String authorizationCode) {
        if (authorizationCode == null || !authorizationCode.startsWith("apple-code-")) {
            throw new IllegalArgumentException("Invalid test Apple authorization code");
        }
        return "apple-refresh-" + authorizationCode.substring("apple-code-".length());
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
