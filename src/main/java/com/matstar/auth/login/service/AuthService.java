package com.matstar.auth.login.service;

import com.matstar.auth.login.dto.AuthLoginResponse;
import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.login.domain.SocialPrincipal;
import com.matstar.auth.login.domain.SocialTokenVerifier;
import com.matstar.auth.identity.service.AuthIdentityService;
import com.matstar.auth.identity.entity.AuthIdentityEntity;
import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.profile.entity.ProfileStatus;
import com.matstar.auth.token.service.RefreshTokenService;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final List<SocialTokenVerifier> socialTokenVerifiers;
    private final AuthIdentityService authIdentityService;
    private final RefreshTokenService refreshTokenService;
    private Map<AuthProvider, SocialTokenVerifier> tokenVerifiers;

    @PostConstruct
    void initializeTokenVerifiers() {
        this.tokenVerifiers = new EnumMap<>(AuthProvider.class);
        for (SocialTokenVerifier tokenVerifier : socialTokenVerifiers) {
            this.tokenVerifiers.put(tokenVerifier.provider(), tokenVerifier);
        }
    }

    public AuthLoginResponse login(AuthProvider provider, String externalToken) {
        return login(provider, externalToken, null);
    }

    public AuthLoginResponse login(AuthProvider provider, String externalToken, String appleDisplayName) {
        SocialTokenVerifier verifier = tokenVerifiers.get(provider);
        if (verifier == null) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }

        SocialPrincipal principal = verifier.verify(externalToken);
        IdentityResult identityResult = loadOrCreateIdentity(provider, principal, appleDisplayName);

        ProfileEntity profile = identityResult.identity().getProfile();
        if (!profile.isActive()) {
            throw new ApiException(GlobalErrorCode.FORBIDDEN);
        }
        return refreshTokenService.issueLoginResponse(profile, provider, identityResult.createdProfile());
    }

    private IdentityResult loadOrCreateIdentity(
            AuthProvider provider,
            SocialPrincipal principal,
            String appleDisplayName
    ) {
        return authIdentityService.findByProviderAndProviderSubject(provider.name(), principal.subject())
                .map(identity -> new IdentityResult(identity, false))
                .orElseGet(() -> createIdentity(provider, principal, appleDisplayName));
    }

    private IdentityResult createIdentity(AuthProvider provider, SocialPrincipal principal, String appleDisplayName) {
        String nickname = resolveNickname(provider, principal, appleDisplayName);
        ProfileEntity profile = new ProfileEntity(
                nickname,
                principal.avatarUrl(),
                ProfileStatus.ACTIVE
        );

        try {
            AuthIdentityEntity identity = authIdentityService.createIdentity(
                    profile,
                    provider.name(),
                    principal.subject()
            );
            return new IdentityResult(identity, true);
        } catch (DataIntegrityViolationException ex) {
            AuthIdentityEntity identity = authIdentityService.loadIdentityAfterConflict(
                    provider.name(),
                    principal.subject()
            );
            return new IdentityResult(identity, false);
        }
    }

    private String resolveNickname(AuthProvider provider, SocialPrincipal principal, String appleDisplayName) {
        String providerNickname = principal.nickname();
        if (providerNickname != null && !providerNickname.isBlank()) {
            return providerNickname.trim();
        }

        if (provider == AuthProvider.APPLE) {
            if (appleDisplayName != null && !appleDisplayName.isBlank()) {
                return appleDisplayName.trim();
            }
            return "Apple 사용자";
        }

        throw new ApiException(GlobalErrorCode.BAD_REQUEST);
    }

    private record IdentityResult(AuthIdentityEntity identity, boolean createdProfile) {
    }
}
