package com.matstar.auth.login.infra;

import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.login.domain.SocialPrincipal;
import com.matstar.auth.login.domain.SocialTokenVerifier;
import com.matstar.auth.token.config.AuthProperties;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Profile("!test")
public class AppleSocialTokenVerifier implements SocialTokenVerifier {

    private static final String APPLE_JWKS_URI = "https://appleid.apple.com/auth/keys";

    private final AuthProperties authProperties;
    private final JwtDecoder jwtDecoder;

    @Autowired
    public AppleSocialTokenVerifier(AuthProperties authProperties) {
        this(authProperties, buildDecoder(authProperties.appleClientId()));
    }

    AppleSocialTokenVerifier(AuthProperties authProperties, JwtDecoder jwtDecoder) {
        this.authProperties = authProperties;
        this.jwtDecoder = jwtDecoder;
    }

    @Override
    public AuthProvider provider() {
        return AuthProvider.APPLE;
    }

    @Override
    public SocialPrincipal verify(String externalToken) {
        if (externalToken == null || externalToken.isBlank()) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }

        if (authProperties.appleClientId() == null || authProperties.appleClientId().isBlank()) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }

        try {
            Jwt jwt = jwtDecoder.decode(externalToken);
            String subject = jwt.getSubject();
            if (subject == null || subject.isBlank()) {
                throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
            }
            return new SocialPrincipal(subject, null, null);
        } catch (JwtException ex) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
    }

    private static JwtDecoder buildDecoder(String audience) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(APPLE_JWKS_URI).build();
        OAuth2TokenValidator<Jwt> validator = new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer("https://appleid.apple.com"),
                jwt -> audience == null || audience.isBlank()
                        ? OAuth2TokenValidatorResult.success()
                        : validateAudience(jwt, audience)
        );
        decoder.setJwtValidator(validator);
        return decoder;
    }

    private static OAuth2TokenValidatorResult validateAudience(Jwt jwt, String audience) {
        List<String> tokenAudience = jwt.getAudience();
        if (tokenAudience.contains(audience)) {
            return OAuth2TokenValidatorResult.success();
        }
        return OAuth2TokenValidatorResult.failure(
                new OAuth2Error("invalid_token", "Apple identity token audience is invalid", null)
        );
    }
}
