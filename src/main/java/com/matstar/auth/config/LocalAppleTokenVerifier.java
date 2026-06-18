package com.matstar.auth.config;

import com.matstar.auth.domain.AuthProvider;
import com.matstar.auth.domain.SocialPrincipal;
import com.matstar.auth.domain.SocialTokenVerifier;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile({"local", "test"})
public class LocalAppleTokenVerifier implements SocialTokenVerifier {

    @Override
    public AuthProvider provider() {
        return AuthProvider.APPLE;
    }

    @Override
    public SocialPrincipal verify(String externalToken) {
        return new SocialPrincipal(
                LocalSocialTokenVerifierHelper.resolveSubject(AuthProvider.APPLE, externalToken),
                null,
                null,
                null
        );
    }
}
