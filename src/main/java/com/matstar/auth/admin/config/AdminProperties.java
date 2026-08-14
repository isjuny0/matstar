package com.matstar.auth.admin.config;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties(prefix = "matstar.admin")
public record AdminProperties(
        @NotBlank @Email String bootstrapEmail,
        @NotBlank String bootstrapPassword,
        @NotNull Duration sessionTtl
) {
}
