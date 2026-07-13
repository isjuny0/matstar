package com.matstar.report.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "report.mail")
public record ReportMailProperties(
        String to,
        String adminUrl
) {
}
