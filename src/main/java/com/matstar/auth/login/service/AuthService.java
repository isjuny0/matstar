package com.matstar.auth.login.service;

import com.matstar.auth.login.dto.AuthLoginResponse;
import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.login.domain.AppleTokenExchangeResult;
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

    public AuthLoginResponse login(AuthProvider provider, String externalToken, String appleDisplayName) {
        return login(provider, externalToken, appleDisplayName, null);
    }

    public AuthLoginResponse login(
            AuthProvider provider,
            String externalToken,
            String appleDisplayName,
            String appleAuthorizationCode
    ) {
        SocialTokenVerifier verifier = tokenVerifiers.get(provider);
        if (verifier == null) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }

        SocialPrincipal principal = verifier.verify(externalToken);
        LoginIdentityResult loginIdentityResult = loadOrCreateIdentity(
                provider,
                verifier,
                principal,
                appleDisplayName,
                appleAuthorizationCode
        );

        ProfileEntity profile = loginIdentityResult.identity().getProfile();
        if (!profile.isActive()) {
            throw new ApiException(GlobalErrorCode.FORBIDDEN);
        }
        if (loginIdentityResult.appleRefreshToken() != null) {
            appleAuthorizationService.storeRefreshToken(profile.getId(), loginIdentityResult.appleRefreshToken());
        }
        return refreshTokenService.issueLoginResponse(profile, provider, loginIdentityResult.createdProfile());
    }

    private LoginIdentityResult loadOrCreateIdentity(
            AuthProvider provider,
            SocialTokenVerifier verifier,
            SocialPrincipal principal,
            String appleDisplayName,
            String appleAuthorizationCode
    ) {
        Optional<AuthIdentityEntity> existingIdentity = authIdentityService.findByProviderAndProviderSubject(
                provider.name(),
                principal.subject()
        );
        if (existingIdentity.isPresent()) {
            return new LoginIdentityResult(
                    existingIdentity.get(),
                    false,
                    exchangeAppleRefreshToken(
                            provider,
                            verifier,
                            principal,
                            appleAuthorizationCode,
                            existingIdentity.get().getProfile().getId()
                    )
            );
        }

        String nickname = resolveNickname(provider, principal, appleDisplayName);
        String appleRefreshToken = exchangeAppleRefreshToken(provider, verifier, principal, appleAuthorizationCode, null);
        IdentityResult identityResult = createIdentity(provider, principal, nickname);
        return new LoginIdentityResult(identityResult.identity(), identityResult.createdProfile(), appleRefreshToken);
    }

    private String exchangeAppleRefreshToken(
            AuthProvider provider,
            SocialTokenVerifier verifier,
            SocialPrincipal verifiedPrincipal,
            String appleAuthorizationCode,
            Long profileId
    ) {
        if (provider != AuthProvider.APPLE || appleAuthorizationCode == null || appleAuthorizationCode.isBlank()) {
            return null;
        }
        if (profileId != null && appleAuthorizationService.hasStoredRefreshToken(profileId)) {
            return null;
        }

        AppleTokenExchangeResult exchangeResult = appleAuthorizationService.exchangeAuthorizationCode(appleAuthorizationCode);
        if (exchangeResult == null) {
            return null;
        }

        SocialPrincipal exchangedPrincipal = verifier.verify(exchangeResult.identityToken());
        if (!verifiedPrincipal.subject().equals(exchangedPrincipal.subject())) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
        return exchangeResult.refreshToken();
    }

    private IdentityResult createIdentity(AuthProvider provider, SocialPrincipal principal, String nickname) {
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
            throw new ApiException(GlobalErrorCode.APPLE_DISPLAY_NAME_REQUIRED);
        }

        throw new ApiException(GlobalErrorCode.BAD_REQUEST);
    }

    private record IdentityResult(AuthIdentityEntity identity, boolean createdProfile) {
    }

    private record LoginIdentityResult(
            AuthIdentityEntity identity,
            boolean createdProfile,
            String appleRefreshToken
    ) {
    }
}
