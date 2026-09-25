package com.matstar.auth.login.service;

import com.matstar.auth.login.domain.AppleTokenClient;
import com.matstar.auth.login.domain.AppleTokenExchangeResult;
import com.matstar.auth.login.domain.SocialPrincipal;
import com.matstar.auth.login.domain.SocialTokenVerifier;
import com.matstar.auth.login.entity.AppleRefreshTokenEntity;
import com.matstar.auth.login.repository.AppleRefreshTokenRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AppleAuthorizationService {

    private final AppleTokenClient appleTokenClient;
    private final AppleRefreshTokenRepository appleRefreshTokenRepository;
    private final AppleRefreshTokenCipher appleRefreshTokenCipher;

    public AppleTokenExchangeResult exchangeAuthorizationCode(String authorizationCode) {
        if (authorizationCode == null || authorizationCode.isBlank()) {
            return null;
        }

        return appleTokenClient.exchangeAuthorizationCode(authorizationCode);
    }

    public String exchangeRefreshTokenForLogin(
            Long profileId,
            String expectedSubject,
            String authorizationCode,
            SocialTokenVerifier tokenVerifier
    ) {
        if (profileId != null && hasStoredRefreshToken(profileId)) {
            return null;
        }
        if (authorizationCode == null || authorizationCode.isBlank()) {
            throw new ApiException(GlobalErrorCode.APPLE_AUTHORIZATION_CODE_REQUIRED);
        }

        AppleTokenExchangeResult exchangeResult = exchangeAuthorizationCode(authorizationCode);
        if (exchangeResult == null) {
            return null;
        }

        SocialPrincipal exchangedPrincipal = tokenVerifier.verify(exchangeResult.identityToken());
        if (!expectedSubject.equals(exchangedPrincipal.subject())) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
        if (exchangeResult.refreshToken() == null || exchangeResult.refreshToken().isBlank()) {
            throw new ApiException(GlobalErrorCode.APPLE_REFRESH_TOKEN_REQUIRED);
        }
        return exchangeResult.refreshToken();
    }

    @Transactional
    public void storeRefreshToken(Long profileId, String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }

        String encryptedRefreshToken = appleRefreshTokenCipher.encrypt(refreshToken);
        appleRefreshTokenRepository.findById(profileId)
                .ifPresentOrElse(
                        token -> token.updateEncryptedRefreshToken(encryptedRefreshToken),
                        () -> appleRefreshTokenRepository.save(new AppleRefreshTokenEntity(profileId, encryptedRefreshToken))
                );
    }

    @Transactional(readOnly = true)
    public boolean hasStoredRefreshToken(Long profileId) {
        return appleRefreshTokenRepository.existsById(profileId);
    }

    @Transactional(readOnly = true)
    public Optional<String> loadEncryptedRefreshToken(Long profileId) {
        return appleRefreshTokenRepository.findById(profileId)
                .map(AppleRefreshTokenEntity::getEncryptedRefreshToken);
    }

    @Transactional
    public void deleteRefreshToken(Long profileId) {
        appleRefreshTokenRepository.deleteById(profileId);
    }

    public void revokeRefreshToken(String refreshToken) {
        appleTokenClient.revokeRefreshToken(refreshToken);
    }
}
