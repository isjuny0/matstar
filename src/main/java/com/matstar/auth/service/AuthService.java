package com.matstar.auth.service;

import com.matstar.auth.api.dto.AuthLoginResponse;
import com.matstar.auth.api.dto.AuthProfileResponse;
import com.matstar.auth.domain.AuthProvider;
import com.matstar.auth.domain.SocialPrincipal;
import com.matstar.auth.domain.SocialTokenVerifier;
import com.matstar.auth.entity.AuthIdentityEntity;
import com.matstar.auth.entity.ProfileEntity;
import com.matstar.auth.entity.ProfileStatus;
import com.matstar.auth.repository.AuthIdentityRepository;
import com.matstar.auth.repository.ProfileRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final List<SocialTokenVerifier> socialTokenVerifiers;
    private final ProfileRepository profileRepository;
    private final AuthIdentityRepository authIdentityRepository;
    private final JwtTokenService jwtTokenService;
    private Map<AuthProvider, SocialTokenVerifier> tokenVerifiers;

    @PostConstruct
    void initializeTokenVerifiers() {
        this.tokenVerifiers = new EnumMap<>(AuthProvider.class);
        for (SocialTokenVerifier tokenVerifier : socialTokenVerifiers) {
            this.tokenVerifiers.put(tokenVerifier.provider(), tokenVerifier);
        }
    }

    @Transactional
    public AuthLoginResponse login(AuthProvider provider, String externalToken, String requestedNickname) {
        SocialTokenVerifier verifier = tokenVerifiers.get(provider);
        if (verifier == null) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }

        SocialPrincipal principal = verifier.verify(externalToken);
        Optional<AuthIdentityEntity> existingIdentity = authIdentityRepository
                .findByProviderAndProviderSubject(provider.name(), principal.subject());
        boolean createdProfile = existingIdentity.isEmpty();
        AuthIdentityEntity identity = existingIdentity.orElseGet(() -> createIdentity(provider, principal, requestedNickname));

        ProfileEntity profile = identity.getProfile();
        if (!profile.isActive()) {
            throw new ApiException(GlobalErrorCode.FORBIDDEN);
        }
        JwtTokenService.AccessToken accessToken = jwtTokenService.createAccessToken(profile, provider);
        return new AuthLoginResponse(
                accessToken.value(),
                "Bearer",
                accessToken.expiresAt(),
                createdProfile,
                new AuthProfileResponse(profile.getId(), profile.getNickname(), profile.getAvatarUrl())
        );
    }

    private AuthIdentityEntity createIdentity(AuthProvider provider, SocialPrincipal principal, String requestedNickname) {
        String nickname = resolveNickname(principal, requestedNickname);
        ProfileEntity profile = new ProfileEntity(
                nickname,
                principal.avatarUrl(),
                ProfileStatus.ACTIVE
        );
        ProfileEntity savedProfile = profileRepository.save(profile);
        AuthIdentityEntity identity = new AuthIdentityEntity(
                savedProfile,
                provider.name(),
                principal.subject(),
                principal.email()
        );
        return authIdentityRepository.save(identity);
    }

    private String resolveNickname(SocialPrincipal principal, String requestedNickname) {
        String providerNickname = principal.nickname();
        if (providerNickname != null && !providerNickname.isBlank()) {
            return providerNickname.trim();
        }

        if (requestedNickname != null && !requestedNickname.isBlank()) {
            return requestedNickname.trim();
        }

        throw new ApiException(GlobalErrorCode.BAD_REQUEST);
    }
}
