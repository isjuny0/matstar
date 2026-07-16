package com.matstar.auth.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matstar.auth.config.AuthProperties;
import com.matstar.auth.domain.AuthenticatedProfile;
import com.matstar.auth.domain.AuthProvider;
import com.matstar.auth.domain.SocialPrincipal;
import com.matstar.auth.repository.ProfileRepository;
import com.matstar.auth.entity.ProfileEntity;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.security.MessageDigest;

@Service
@RequiredArgsConstructor
public class JwtTokenService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String TOKEN_TYPE = "Bearer";

    private final AuthProperties authProperties;
    private final ObjectMapper objectMapper;
    private final ProfileRepository profileRepository;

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

    public AuthenticatedProfile validateAccessToken(String accessToken) {
        try {
            List<String> parts = splitToken(accessToken);
            String signingInput = parts.get(0) + "." + parts.get(1);
            byte[] expectedSignature = sign(signingInput);
            byte[] actualSignature = Base64.getUrlDecoder().decode(parts.get(2));
            if (!MessageDigest.isEqual(expectedSignature, actualSignature)) {
                throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
            }

            Map<String, Object> header = readPayload(parts.get(0));
            Map<String, Object> payload = readPayload(parts.get(1));
            validateHeader(header);
            validateIssuer(payload);
            validateExpiration(payload);

            Long profileId = resolveLongClaim(payload.get("profile_id"));
            String provider = resolveStringClaim(payload.get("provider"));
            String nickname = resolveStringClaim(payload.get("nickname"));
            ProfileEntity profile = profileRepository.findById(profileId)
                    .orElseThrow(() -> new ApiException(GlobalErrorCode.UNAUTHORIZED));
            if (!"ACTIVE".equals(profile.getStatus())) {
                throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
            }
            return new AuthenticatedProfile(profileId, provider, nickname);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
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

    private List<String> splitToken(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }

        String[] parts = accessToken.split("\\.");
        if (parts.length != 3) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
        return List.of(parts);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> readPayload(String encodedValue) throws IOException {
        byte[] decoded = Base64.getUrlDecoder().decode(encodedValue);
        return objectMapper.readValue(decoded, LinkedHashMap.class);
    }

    private void validateHeader(Map<String, Object> header) {
        if (!"HS256".equals(header.get("alg"))) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
    }

    private void validateIssuer(Map<String, Object> payload) {
        Object issuer = payload.get("iss");
        if (issuer == null || !authProperties.issuer().equals(issuer.toString())) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
    }

    private void validateExpiration(Map<String, Object> payload) {
        Long exp = resolveLongClaim(payload.get("exp"));
        if (Instant.now().getEpochSecond() >= exp) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
    }

    private Long resolveLongClaim(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String string && !string.isBlank()) {
            return Long.parseLong(string);
        }
        throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
    }

    private String resolveStringClaim(Object value) {
        if (value == null) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
        String resolved = value.toString();
        if (resolved.isBlank()) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
        return resolved;
    }
}
