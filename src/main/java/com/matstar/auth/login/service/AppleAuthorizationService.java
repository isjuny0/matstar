package com.matstar.auth.login.service;

import com.matstar.auth.login.domain.AppleTokenClient;
import com.matstar.auth.login.domain.AppleTokenExchangeResult;
import com.matstar.auth.login.entity.AppleRefreshTokenEntity;
import com.matstar.auth.login.repository.AppleRefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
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
    public boolean hasStoredRefreshToken(Long profileId) {
        return appleRefreshTokenRepository.existsById(profileId);
    }

    @Transactional(readOnly = true)
    public Optional<String> loadRefreshTokenForRevocation(Long profileId) {
        return appleRefreshTokenRepository.findById(profileId)
                .map(AppleRefreshTokenEntity::getEncryptedRefreshToken)
                .flatMap(encryptedRefreshToken -> decryptForRevocation(profileId, encryptedRefreshToken));
    }

    private Optional<String> decryptForRevocation(Long profileId, String encryptedRefreshToken) {
        try {
            return Optional.of(appleRefreshTokenCipher.decrypt(encryptedRefreshToken));
        } catch (RuntimeException ex) {
            log.error("Apple refresh token decryption failed. Apple authorization revocation will be skipped: profileId={}", profileId, ex);
            return Optional.empty();
        }
    }

    @Transactional
    public void deleteRefreshToken(Long profileId) {
        appleRefreshTokenRepository.deleteById(profileId);
    }

    public void revokeRefreshToken(String refreshToken) {
        appleTokenClient.revokeRefreshToken(refreshToken);
    }
}
