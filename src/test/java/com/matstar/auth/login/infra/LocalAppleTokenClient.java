package com.matstar.auth.login.infra;

import com.matstar.auth.login.domain.AppleTokenClient;
import com.matstar.auth.login.domain.AppleTokenExchangeResult;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
@Profile("test")
public class LocalAppleTokenClient implements AppleTokenClient {

    private final List<String> revokedRefreshTokens = new ArrayList<>();
    private final Set<String> exchangedAuthorizationCodes = new HashSet<>();
    private boolean revocationFails;

    @Override
    public AppleTokenExchangeResult exchangeAuthorizationCode(String authorizationCode) {
        if (authorizationCode == null || !authorizationCode.startsWith("apple-code-")) {
            throw new IllegalArgumentException("Invalid test Apple authorization code");
        }
        if (!exchangedAuthorizationCodes.add(authorizationCode)) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
        String codeValue = authorizationCode.substring("apple-code-".length());
        String subject = codeValue.split("#", 2)[0];
        return new AppleTokenExchangeResult("apple-refresh-" + codeValue, "apple-token-" + subject);
    }

    @Override
    public void revokeRefreshToken(String refreshToken) {
        if (revocationFails) {
            throw new IllegalStateException("Apple authorization revocation failed");
        }
        revokedRefreshTokens.add(refreshToken);
    }

    public List<String> revokedRefreshTokens() {
        return List.copyOf(revokedRefreshTokens);
    }

    public void failRevocations() {
        revocationFails = true;
    }

    public void allowRevocations() {
        revocationFails = false;
    }

    public void clear() {
        revokedRefreshTokens.clear();
        exchangedAuthorizationCodes.clear();
        revocationFails = false;
    }
}
