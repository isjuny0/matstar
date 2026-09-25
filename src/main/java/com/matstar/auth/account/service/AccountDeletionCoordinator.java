package com.matstar.auth.account.service;

import com.matstar.auth.account.api.dto.AccountDeletionResponse;
import com.matstar.auth.account.domain.AppleConnectionStatus;
import com.matstar.auth.login.service.AppleRevocationTaskService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AccountDeletionCoordinator {

    private final AccountDeletionService accountDeletionService;
    private final AppleRevocationTaskService appleRevocationTaskService;

    public AccountDeletionResponse deleteAccount(Long profileId) {
        AccountDeletionService.DeletionWork work = accountDeletionService.deleteAccount(profileId);
        if (!work.appleAccount()) {
            return new AccountDeletionResponse(AppleConnectionStatus.NOT_APPLICABLE);
        }
        if (work.revocationTaskId() == null) {
            return new AccountDeletionResponse(AppleConnectionStatus.MANUAL_REQUIRED);
        }
        return new AccountDeletionResponse(appleRevocationTaskService.processReadyTask(work.revocationTaskId()));
    }
}
