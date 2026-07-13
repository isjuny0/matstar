package com.matstar.report.service;

import com.matstar.report.config.ReportMailProperties;
import com.matstar.report.domain.ReportCreatedEvent;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

@Slf4j
@Service
public class ReportNotificationService {

    private static final DateTimeFormatter CREATED_AT_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.of("Asia/Seoul"));

    private final JavaMailSender mailSender;
    private final ReportMailProperties reportMailProperties;
    private final MeterRegistry meterRegistry;
    private final TaskExecutor reportMailTaskExecutor;

    public ReportNotificationService(
            JavaMailSender mailSender,
            ReportMailProperties reportMailProperties,
            MeterRegistry meterRegistry,
            @Qualifier("reportMailTaskExecutor") TaskExecutor reportMailTaskExecutor
    ) {
        this.mailSender = mailSender;
        this.reportMailProperties = reportMailProperties;
        this.meterRegistry = meterRegistry;
        this.reportMailTaskExecutor = reportMailTaskExecutor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void sendReportCreatedMail(ReportCreatedEvent event) {
        try {
            reportMailTaskExecutor.execute(() -> sendReportCreatedMailAsync(event));
        } catch (TaskRejectedException ex) {
            meterRegistry.counter("report.mail.submit.rejected").increment();
            log.warn("failed to submit report mail task for reportId={}", event.reportId(), ex);
        }
    }

    private void sendReportCreatedMailAsync(ReportCreatedEvent event) {
        try {
            mailSender.send(buildMailMessage(event));
            meterRegistry.counter("report.mail.send.success").increment();
        } catch (MailException ex) {
            meterRegistry.counter("report.mail.send.failure").increment();
            log.warn("failed to send report mail for reportId={}", event.reportId(), ex);
        }
    }

    private SimpleMailMessage buildMailMessage(ReportCreatedEvent event) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(reportMailProperties.to());
        message.setSubject("[맛스타] 신규 신고 접수 #" + event.reportId());
        message.setText(buildBody(event));
        return message;
    }

    private String buildBody(ReportCreatedEvent event) {
        StringBuilder body = new StringBuilder();
        body.append("신고 ID: ").append(event.reportId()).append('\n');
        body.append("신고자 ID: ").append(event.reporterId()).append('\n');
        body.append("신고자 닉네임: ").append(event.reporterNickname()).append('\n');
        body.append("대상 타입: ").append(event.targetType()).append('\n');
        body.append("대상 ID: ").append(event.targetId()).append('\n');
        body.append("신고 사유: ").append(event.reason()).append('\n');
        body.append("생성 시각: ").append(CREATED_AT_FORMATTER.format(event.createdAt())).append('\n');
        body.append("대상 스냅샷: ").append(event.targetSnapshot()).append('\n');
        if (reportMailProperties.adminUrl() != null && !reportMailProperties.adminUrl().isBlank()) {
            body.append("관리자 링크: ").append(reportMailProperties.adminUrl()).append("/reports/").append(event.reportId()).append('\n');
        }
        return body.toString();
    }
}
