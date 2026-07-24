package com.matstar.auth.login.infra;

import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.login.domain.SocialPrincipal;
import com.matstar.auth.login.domain.SocialTokenVerifier;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("test")
public class LocalAppleTokenVerifier implements SocialTokenVerifier {

    @Override
    public AuthProvider provider() {
        return AuthProvider.APPLE;
    }

    @Override
    public SocialPrincipal verify(String externalToken) {
        return new SocialPrincipal(
                LocalTokenVerifierHelper.resolveSubject(AuthProvider.APPLE, externalToken),
                null,
                null
        );
    }
}
