package com.matstar.auth.token.service;

import com.matstar.auth.login.dto.AuthLoginResponse;
import com.matstar.auth.login.dto.AuthProfileResponse;
import com.matstar.auth.login.domain.AuthProvider;
import com.matstar.auth.token.dto.TokenRefreshResponse;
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
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String ACCESS_TOKEN_TYPE = "Bearer";

    private final AuthProperties authProperties;
    private final JwtTokenService jwtTokenService;
    private final ProfileRepository profileRepository;
    private final RefreshTokenRepository refreshTokenRepository;

    @Transactional
    public AuthLoginResponse issueLoginResponse(ProfileEntity profile, AuthProvider provider, boolean createdProfile) {
        ProfileEntity lockedProfile = profileRepository.findByIdForUpdate(profile.getId())
                .orElseThrow(() -> new ApiException(GlobalErrorCode.UNAUTHORIZED));
        String refreshToken = replaceActiveRefreshToken(lockedProfile, provider, Instant.now());
        JwtTokenService.AccessToken accessToken = jwtTokenService.createAccessToken(lockedProfile);
        return buildLoginResponse(lockedProfile, accessToken, createdProfile, refreshToken);
    }

    @Transactional
    public TokenRefreshResponse refresh(String presentedRefreshToken) {
        String tokenHash = hash(presentedRefreshToken);
        RefreshTokenEntity storedToken = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.UNAUTHORIZED));

        Long profileId = storedToken.getProfile().getId();
        // 프로필 상태 변경·탈퇴와 같은 순서로 프로필을 먼저 잠근다.
        ProfileEntity profile = profileRepository.findByIdForUpdate(profileId)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.UNAUTHORIZED));
        if (!profile.isActive()) {
            throw new ApiException(GlobalErrorCode.FORBIDDEN);
        }

        Instant now = Instant.now();
        storedToken = loadActiveStoredTokenForUpdate(tokenHash, now);
        AuthProvider provider = AuthProvider.from(storedToken.getProvider());
        storedToken.revoke(now);

        String nextRefreshToken = replaceActiveRefreshToken(profile, provider, now);
        JwtTokenService.AccessToken accessToken = jwtTokenService.createAccessToken(profile);
        return new TokenRefreshResponse(accessToken.value(), accessToken.expiresAt(), nextRefreshToken);
    }

    @Transactional
    public void revokeRefreshToken(String presentedRefreshToken) {
        String tokenHash = hash(presentedRefreshToken);
        refreshTokenRepository.revokeIfActiveByTokenHash(tokenHash, Instant.now());
    }

    @Transactional
    public void revokeByProfileId(Long profileId) {
        if (profileId == null) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
        revokeByProfileId(profileId, Instant.now());
    }

    private AuthLoginResponse buildLoginResponse(
            ProfileEntity profile,
            JwtTokenService.AccessToken accessToken,
            boolean createdProfile,
            String refreshToken
    ) {
        return new AuthLoginResponse(
                accessToken.value(),
                ACCESS_TOKEN_TYPE,
                accessToken.expiresAt(),
                createdProfile,
                new AuthProfileResponse(profile.getId(), profile.getNickname(), profile.getAvatarUrl()),
                refreshToken
        );
    }

    private String replaceActiveRefreshToken(ProfileEntity profile, AuthProvider provider, Instant now) {
        revokeByProfileId(profile.getId(), now);

        Instant expiresAt = now.plus(resolveRefreshTokenTtl());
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

    private void revokeByProfileId(Long profileId, Instant revokedAt) {
        refreshTokenRepository.revokeActiveByProfileId(profileId, revokedAt);
    }

    private RefreshTokenEntity loadActiveStoredTokenForUpdate(String tokenHash, Instant now) {
        RefreshTokenEntity storedToken = refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> new ApiException(GlobalErrorCode.UNAUTHORIZED));
        if (storedToken.isRevoked() || storedToken.isExpired(now)) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
        return storedToken;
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
        } catch (NoSuchAlgorithmException ex) {
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
    }

    private Duration resolveRefreshTokenTtl() {
        return authProperties.refreshTokenTtl() == null ? Duration.ofDays(30) : authProperties.refreshTokenTtl();
    }
}
