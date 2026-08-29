package com.matstar.auth.login.infra;

import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.login.domain.SocialPrincipal;
import com.matstar.auth.login.domain.SocialTokenVerifier;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("test")
public class LocalAppleTokenVerifier implements SocialTokenVerifier {

    private static final String SYNTHETIC_TOKEN_PREFIX = "apple-token-";

    @Override
    public AuthProvider provider() {
        return AuthProvider.APPLE;
    }

    @Override
    public SocialPrincipal verify(String externalToken) {
        if (externalToken == null || !externalToken.startsWith(SYNTHETIC_TOKEN_PREFIX)) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }

        return new SocialPrincipal(
                LocalTokenVerifierHelper.resolveSubject(AuthProvider.APPLE, externalToken),
                null,
                null
        );
    }
}
