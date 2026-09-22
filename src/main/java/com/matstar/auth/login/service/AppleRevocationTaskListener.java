package com.matstar.auth.login.service;

import com.matstar.auth.login.domain.AppleRevocationTaskCreatedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class AppleRevocationTaskListener {

    private final AppleRevocationTaskService appleRevocationTaskService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void processCreatedTask(AppleRevocationTaskCreatedEvent event) {
        appleRevocationTaskService.processReadyTask(event.taskId());
    }
}
