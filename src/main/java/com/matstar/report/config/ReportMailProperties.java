package com.matstar.report.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;

@Validated
@ConfigurationProperties(prefix = "report.mail")
public record ReportMailProperties(
        @NotBlank
        String to,
        String adminUrl
) {
}
