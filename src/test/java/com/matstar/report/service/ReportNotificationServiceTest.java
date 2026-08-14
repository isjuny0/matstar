package com.matstar.report.service;

import com.matstar.report.config.ReportMailProperties;
import com.matstar.report.domain.ReportCreatedEvent;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskExecutor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.argThat;

@DisplayName("신고 알림 메일")
class ReportNotificationServiceTest {

    @Test
    @DisplayName("신고 알림 메일에는 개인정보 스냅샷을 포함하지 않는다")
    void sendReportCreatedMailExcludesPersonalData() {
        // given
        JavaMailSender mailSender = mock(JavaMailSender.class);
        doNothing().when(mailSender).send(any(SimpleMailMessage.class));
        TaskExecutor directExecutor = Runnable::run;
        ReportNotificationService service = new ReportNotificationService(
                mailSender,
                new ReportMailProperties("operator@example.com", "https://admin.example.com"),
                new SimpleMeterRegistry(),
                directExecutor
        );

        ReportCreatedEvent event = new ReportCreatedEvent(42L, Instant.parse("2026-08-15T00:00:00Z"));

        // when
        service.sendReportCreatedMail(event);

        // then
        verify(mailSender).send(argThat((SimpleMailMessage message) -> {
            String body = message.getText();
            return body != null
                    && body.contains("신고 ID: 42")
                    && body.contains("관리자 링크: https://admin.example.com/reports/42")
                    && !body.contains("신고자")
                    && !body.contains("대상")
                    && !body.contains("스냅샷");
        }));
    }
}
