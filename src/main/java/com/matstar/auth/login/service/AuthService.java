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
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final List<SocialTokenVerifier> socialTokenVerifiers;
    private final AuthIdentityService authIdentityService;
    private final RefreshTokenService refreshTokenService;
    private final AppleAuthorizationService appleAuthorizationService;
    private Map<AuthProvider, SocialTokenVerifier> tokenVerifiers;

    @PostConstruct
    void initializeTokenVerifiers() {
        this.tokenVerifiers = new EnumMap<>(AuthProvider.class);
        for (SocialTokenVerifier tokenVerifier : socialTokenVerifiers) {
            this.tokenVerifiers.put(tokenVerifier.provider(), tokenVerifier);
        }
    }

    public AuthLoginResponse login(AuthProvider provider, String externalToken) {
        return login(provider, externalToken, null, null);
    }

    public AuthLoginResponse login(
            AuthProvider provider,
            String externalToken,
            String appleDisplayName,
            String appleAuthorizationCode
    ) {
        SocialTokenVerifier verifier = resolveTokenVerifier(provider);
        SocialPrincipal principal = verifier.verify(externalToken);
        Optional<AuthIdentityEntity> existingIdentity = findExistingIdentity(provider, principal);
        String newProfileNickname = existingIdentity.isEmpty()
                ? resolveNickname(provider, principal, appleDisplayName)
                : null;
        String pendingAppleRefreshToken = verifyAppleAuthorizationBeforeProfileCreation(
                provider,
                existingIdentity.map(identity -> identity.getProfile().getId()).orElse(null),
                principal,
                verifier,
                appleAuthorizationCode
        );
        LoginIdentityResult loginIdentity = existingIdentity
                .map(identity -> new LoginIdentityResult(identity, false))
                .orElseGet(() -> createIdentity(provider, principal, newProfileNickname));
        ProfileEntity profile = loginIdentity.identity().getProfile();

        validateActiveProfile(profile);
        if (pendingAppleRefreshToken != null) {
            appleAuthorizationService.storeRefreshToken(profile.getId(), pendingAppleRefreshToken);
        }
        return refreshTokenService.issueLoginResponse(profile, provider, loginIdentity.createdProfile());
    }

    private SocialTokenVerifier resolveTokenVerifier(AuthProvider provider) {
        SocialTokenVerifier verifier = tokenVerifiers.get(provider);
        if (verifier == null) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }
        return verifier;
    }

    private Optional<AuthIdentityEntity> findExistingIdentity(
            AuthProvider provider,
            SocialPrincipal principal
    ) {
        return authIdentityService.findByProviderAndProviderSubject(
                provider.name(),
                principal.subject()
        );
    }

    private LoginIdentityResult createIdentity(
            AuthProvider provider,
            SocialPrincipal principal,
            String nickname
    ) {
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
            return new LoginIdentityResult(identity, true);
        } catch (DataIntegrityViolationException ex) {
            AuthIdentityEntity identity = authIdentityService.loadIdentityAfterConflict(
                    provider.name(),
                    principal.subject()
            );
            return new LoginIdentityResult(identity, false);
        }
    }

    private String resolveNickname(AuthProvider provider, SocialPrincipal principal, String appleDisplayName) {
        if (provider == AuthProvider.APPLE) {
            if (appleDisplayName != null && !appleDisplayName.isBlank()) {
                return appleDisplayName.trim();
            }
            throw new ApiException(GlobalErrorCode.APPLE_DISPLAY_NAME_REQUIRED);
        }

        String providerNickname = principal.nickname();
        if (providerNickname != null && !providerNickname.isBlank()) {
            return providerNickname.trim();
        }

        throw new ApiException(GlobalErrorCode.BAD_REQUEST);
    }

    private void validateActiveProfile(ProfileEntity profile) {
        if (!profile.isActive()) {
            throw new ApiException(GlobalErrorCode.FORBIDDEN);
        }
    }

    private String verifyAppleAuthorizationBeforeProfileCreation(
            AuthProvider provider,
            Long existingProfileId,
            SocialPrincipal principal,
            SocialTokenVerifier verifier,
            String appleAuthorizationCode
    ) {
        if (provider != AuthProvider.APPLE) {
            return null;
        }
        return appleAuthorizationService.exchangeRefreshTokenForLogin(
                existingProfileId,
                principal.subject(),
                appleAuthorizationCode,
                verifier
        );
    }

    private record LoginIdentityResult(
            AuthIdentityEntity identity,
            boolean createdProfile
    ) {
    }
}
