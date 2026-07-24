package com.matstar.auth.token.service;

import com.matstar.auth.login.dto.AuthLoginResponse;
import com.matstar.auth.login.dto.AuthProfileResponse;
import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.token.entity.RefreshTokenEntity;
import com.matstar.auth.token.repository.RefreshTokenRepository;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.auth.token.config.AuthProperties;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final AuthProperties authProperties;
    private final JwtTokenService jwtTokenService;
    private final ProfileRepository profileRepository;
    private final RefreshTokenRepository refreshTokenRepository;

    @Transactional
    public AuthLoginResponse issueLoginResponse(ProfileEntity profile, AuthProvider provider, boolean createdProfile) {
        ProfileEntity lockedProfile = profileRepository.findByIdForUpdate(profile.getId())
                .orElseThrow(() -> new ApiException(GlobalErrorCode.UNAUTHORIZED));
        String refreshToken = issueRefreshToken(lockedProfile, provider);
        JwtTokenService.AccessToken accessToken = jwtTokenService.createAccessToken(lockedProfile);
        return buildLoginResponse(lockedProfile, accessToken, createdProfile, refreshToken);
    }

    @Transactional
    public AuthLoginResponse refresh(String presentedRefreshToken) {
        String tokenHash = hash(presentedRefreshToken);
        RefreshTokenEntity refreshToken = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.UNAUTHORIZED));

        Long profileId = refreshToken.getProfile().getId();
        ProfileEntity profile = profileRepository.findByIdForUpdate(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.UNAUTHORIZED));
        if (!profile.isActive()) {
            throw new ApiException(GlobalErrorCode.FORBIDDEN);
        }

        refreshToken = loadActiveRefreshTokenForUpdate(tokenHash);
        AuthProvider provider = AuthProvider.from(refreshToken.getProvider());
        refreshToken.revoke(Instant.now());

        String nextRefreshToken = issueRefreshToken(profile, provider);
        JwtTokenService.AccessToken accessToken = jwtTokenService.createAccessToken(profile);
        return buildLoginResponse(profile, accessToken, false, nextRefreshToken);
    }

    @Transactional
    public void revoke(String presentedRefreshToken) {
        String tokenHash = hash(presentedRefreshToken);
        refreshTokenRepository.revokeByTokenHash(tokenHash, Instant.now());
    }

    @Transactional
    public void revokeByProfileId(Long profileId) {
        if (profileId == null) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
        refreshTokenRepository.revokeActiveByProfileId(profileId, Instant.now());
    }

    private AuthLoginResponse buildLoginResponse(
            ProfileEntity profile,
            JwtTokenService.AccessToken accessToken,
            boolean createdProfile,
            String refreshToken
    ) {
        return new AuthLoginResponse(
                accessToken.value(),
                "Bearer",
                accessToken.expiresAt(),
                createdProfile,
                new AuthProfileResponse(profile.getId(), profile.getNickname(), profile.getAvatarUrl()),
                refreshToken
        );
    }

    private String issueRefreshToken(ProfileEntity profile, AuthProvider provider) {
        revokeByProfileId(profile.getId());

        Instant expiresAt = Instant.now().plus(resolveRefreshTokenTtl());
        String rawToken = generateTokenValue();
        RefreshTokenEntity refreshToken = new RefreshTokenEntity(
                profile,
                provider.name(),
                hash(rawToken),
                expiresAt
        );
        refreshTokenRepository.save(refreshToken);
        return rawToken;
    }

    private RefreshTokenEntity loadActiveRefreshTokenForUpdate(String tokenHash) {
        RefreshTokenEntity refreshToken = refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.UNAUTHORIZED));
        Instant now = Instant.now();
        if (refreshToken.isRevoked() || refreshToken.isExpired(now)) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
        return refreshToken;
    }

    private String generateTokenValue() {
        byte[] buffer = new byte[32];
        SECURE_RANDOM.nextBytes(buffer);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(buffer);
    }

    private String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
    }

    private Duration resolveRefreshTokenTtl() {
        return authProperties.refreshTokenTtl() == null ? Duration.ofDays(30) : authProperties.refreshTokenTtl();
    }
}
