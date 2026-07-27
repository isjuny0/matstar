package com.matstar.auth.admin.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "matstar.admin")
public record AdminProperties(
        @NotBlank String token
) {
}
