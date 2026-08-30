package com.matstar.auth.login.service;

import com.matstar.auth.login.domain.AppleTokenClient;
import com.matstar.auth.login.domain.AppleTokenExchangeResult;
import com.matstar.auth.login.entity.AppleRefreshTokenEntity;
import com.matstar.auth.login.repository.AppleRefreshTokenRepository;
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
    public Optional<String> loadRefreshToken(Long profileId) {
        return appleRefreshTokenRepository.findById(profileId)
                .map(AppleRefreshTokenEntity::getEncryptedRefreshToken)
                .map(appleRefreshTokenCipher::decrypt);
    }

    @Transactional
    public void deleteRefreshToken(Long profileId) {
        appleRefreshTokenRepository.deleteById(profileId);
    }

    public void revokeRefreshToken(String refreshToken) {
        appleTokenClient.revokeRefreshToken(refreshToken);
    }
}
