package com.matstar.auth.login.service;

import com.matstar.auth.login.domain.AppleAccountDeletedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
@Slf4j
public class AppleAccountRevocationListener {

    private final AppleAuthorizationService appleAuthorizationService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void revokeAppleAuthorization(AppleAccountDeletedEvent event) {
        try {
            appleAuthorizationService.revokeRefreshToken(event.refreshToken());
        } catch (Exception ex) {
            log.error("Apple token revocation failed after account deletion", ex);
        }
    }
}
