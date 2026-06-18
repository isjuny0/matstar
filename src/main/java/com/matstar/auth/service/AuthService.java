package com.matstar.auth.service;

import com.matstar.auth.api.dto.AuthLoginResponse;
import com.matstar.auth.api.dto.AuthProfileResponse;
import com.matstar.auth.domain.AuthProvider;
import com.matstar.auth.domain.SocialPrincipal;
import com.matstar.auth.domain.SocialTokenVerifier;
import com.matstar.auth.entity.AuthIdentityEntity;
import com.matstar.auth.entity.ProfileEntity;
import com.matstar.auth.repository.AuthIdentityRepository;
import com.matstar.auth.repository.ProfileRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class AuthService {

    private final Map<AuthProvider, SocialTokenVerifier> tokenVerifiers;
    private final ProfileRepository profileRepository;
    private final AuthIdentityRepository authIdentityRepository;
    private final JwtTokenService jwtTokenService;

    public AuthService(
            List<SocialTokenVerifier> tokenVerifiers,
            ProfileRepository profileRepository,
            AuthIdentityRepository authIdentityRepository,
            JwtTokenService jwtTokenService
    ) {
        this.tokenVerifiers = new EnumMap<>(AuthProvider.class);
        for (SocialTokenVerifier tokenVerifier : tokenVerifiers) {
            this.tokenVerifiers.put(tokenVerifier.provider(), tokenVerifier);
        }
        this.profileRepository = profileRepository;
        this.authIdentityRepository = authIdentityRepository;
        this.jwtTokenService = jwtTokenService;
    }

    @Transactional
    public AuthLoginResponse login(AuthProvider provider, String externalToken) {
        SocialTokenVerifier verifier = tokenVerifiers.get(provider);
        if (verifier == null) {
            throw new ApiException(GlobalErrorCode.BAD_REQUEST);
        }

        SocialPrincipal principal = verifier.verify(externalToken);
        Optional<AuthIdentityEntity> existingIdentity = authIdentityRepository
                .findByProviderAndProviderSubject(provider.name(), principal.subject());
        boolean createdProfile = existingIdentity.isEmpty();
        AuthIdentityEntity identity = existingIdentity.orElseGet(() -> createIdentity(provider, principal));

        ProfileEntity profile = identity.getProfile();
        String accessToken = jwtTokenService.createAccessToken(profile, provider, principal);
        return new AuthLoginResponse(
                accessToken,
                "Bearer",
                jwtTokenService.calculateExpirationAt(),
                createdProfile,
                new AuthProfileResponse(profile.getId(), profile.getNickname(), profile.getAvatarUrl())
        );
    }

    private AuthIdentityEntity createIdentity(AuthProvider provider, SocialPrincipal principal) {
        ProfileEntity profile = new ProfileEntity(
                NicknameGenerator.generate(provider, principal.subject()),
                principal.avatarUrl(),
                "ACTIVE"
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
}
