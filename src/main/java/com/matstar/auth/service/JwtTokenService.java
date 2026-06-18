package com.matstar.auth.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.config.AuthProperties;
import com.matstar.auth.domain.AuthProvider;
import com.matstar.auth.domain.SocialPrincipal;
import com.matstar.auth.entity.ProfileEntity;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class JwtTokenService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String TOKEN_TYPE = "Bearer";

    private final AuthProperties authProperties;
    private final ObjectMapper objectMapper;

    public JwtTokenService(AuthProperties authProperties, ObjectMapper objectMapper) {
        this.authProperties = authProperties;
        this.objectMapper = objectMapper;
    }

    public String createAccessToken(ProfileEntity profile, AuthProvider provider, SocialPrincipal principal) {
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plus(resolveTokenTtl());

        Map<String, Object> header = Map.of(
                "alg", "HS256",
                "typ", TOKEN_TYPE
        );

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("iss", authProperties.issuer());
        payload.put("sub", "profile:" + profile.getId());
        payload.put("iat", issuedAt.getEpochSecond());
        payload.put("exp", expiresAt.getEpochSecond());
        payload.put("profile_id", profile.getId());
        payload.put("provider", provider.name());
        payload.put("provider_subject", principal.subject());
        payload.put("nickname", profile.getNickname());
        if (principal.email() != null && !principal.email().isBlank()) {
            payload.put("email", principal.email());
        }
        if (principal.avatarUrl() != null && !principal.avatarUrl().isBlank()) {
            payload.put("avatar_url", principal.avatarUrl());
        }

        try {
            String encodedHeader = encode(objectMapper.writeValueAsBytes(header));
            String encodedPayload = encode(objectMapper.writeValueAsBytes(payload));
            String signingInput = encodedHeader + "." + encodedPayload;
            String signature = encode(sign(signingInput));
            return signingInput + "." + signature;
        } catch (JsonProcessingException ex) {
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
    }

    public Instant calculateExpirationAt() {
        return Instant.now().plus(resolveTokenTtl());
    }

    private Duration resolveTokenTtl() {
        return authProperties.tokenTtl() == null ? Duration.ofDays(30) : authProperties.tokenTtl();
    }

    private byte[] sign(String signingInput) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(authProperties.jwtSecret().getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            return mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new ApiException(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
    }

    private String encode(byte[] value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }
}
