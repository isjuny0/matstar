package com.matstar.auth.login.job;

import com.matstar.auth.login.service.AppleRevocationTaskService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AppleRevocationTaskScheduler {

    private final AppleRevocationTaskService appleRevocationTaskService;

    @Scheduled(cron = "0 * * * * *")
    public void retryAppleAuthorizationRevocations() {
        appleRevocationTaskService.retryDueTasks();
    }
}
