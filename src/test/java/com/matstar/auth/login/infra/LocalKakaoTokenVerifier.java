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
public class LocalKakaoTokenVerifier implements SocialTokenVerifier {

    private static final String[] SYNTHETIC_TOKEN_PREFIXES = {
            "kakao-token-",
            "jwt-auth-token",
            "friend-",
            "invite-",
            "rating-",
            "map-rating-"
    };

    @Override
    public AuthProvider provider() {
        return AuthProvider.KAKAO;
    }

    @Override
    public SocialPrincipal verify(String externalToken) {
        if ("invalid-token".equals(externalToken)) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }

        if (!isSyntheticToken(externalToken)) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }

        return new SocialPrincipal(
                LocalTokenVerifierHelper.resolveSubject(AuthProvider.KAKAO, externalToken),
                LocalTokenVerifierHelper.resolveNickname(AuthProvider.KAKAO, externalToken),
                null
        );
    }

    private boolean isSyntheticToken(String externalToken) {
        if (externalToken == null || externalToken.isBlank()) {
            return false;
        }

        for (String prefix : SYNTHETIC_TOKEN_PREFIXES) {
            if (externalToken.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
