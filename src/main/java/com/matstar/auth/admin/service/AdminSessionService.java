package com.matstar.auth.admin.service;

import com.matstar.auth.admin.config.AdminProperties;
import com.matstar.auth.admin.domain.AdminPrincipal;
import com.matstar.auth.admin.entity.AdminSessionEntity;
import com.matstar.auth.admin.entity.AdminUserEntity;
import com.matstar.auth.admin.repository.AdminSessionRepository;
import com.matstar.auth.admin.repository.AdminUserRepository;
import com.matstar.global.exception.ApiException;
import com.matstar.global.exception.GlobalErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AdminSessionService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final AdminProperties adminProperties;
    private final AdminUserRepository adminUserRepository;
    private final AdminSessionRepository adminSessionRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public AdminSession login(String email, String password) {
        AdminUserEntity adminUser = adminUserRepository.findByEmail(normalizeEmail(email))
                .orElseThrow(() -> new ApiException(GlobalErrorCode.UNAUTHORIZED));
        if (!passwordEncoder.matches(password, adminUser.getPasswordHash())) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }

        Instant now = Instant.now();
        String token = createToken();
        String csrfToken = createToken();
        Instant expiresAt = now.plus(adminProperties.sessionTtl());
        adminSessionRepository.save(new AdminSessionEntity(
                adminUser,
                hashToken(token),
                hashToken(csrfToken),
                expiresAt,
                now
        ));
        adminUser.markLoggedIn(now);
        return new AdminSession(token, csrfToken, new AdminPrincipal(adminUser.getId(), adminUser.getEmail()), expiresAt);
    }

    @Transactional(readOnly = true)
    public Optional<AdminPrincipal> authenticate(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }

        return adminSessionRepository.findByTokenHash(hashToken(token))
                .filter(session -> session.isActive(Instant.now()))
                .map(session -> new AdminPrincipal(session.getAdminUser().getId(), session.getAdminUser().getEmail()));
    }

    @Transactional
    public void logout(String token) {
        if (token == null || token.isBlank()) {
            return;
        }
        adminSessionRepository.findByTokenHash(hashToken(token))
                .ifPresent(session -> session.revoke(Instant.now()));
    }

    @Transactional(readOnly = true)
    public boolean isCsrfTokenValid(String sessionToken, String csrfToken) {
        if (sessionToken == null || sessionToken.isBlank() || csrfToken == null || csrfToken.isBlank()) {
            return false;
        }

        return adminSessionRepository.findByTokenHash(hashToken(sessionToken))
                .filter(session -> session.isActive(Instant.now()))
                .map(AdminSessionEntity::getCsrfTokenHash)
                .filter(csrfTokenHash -> MessageDigest.isEqual(
                        csrfTokenHash.getBytes(StandardCharsets.UTF_8),
                        hashToken(csrfToken).getBytes(StandardCharsets.UTF_8)
                ))
                .isPresent();
    }

    private String normalizeEmail(String email) {
        if (email == null) {
            throw new ApiException(GlobalErrorCode.UNAUTHORIZED);
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String createToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hashToken(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256을 사용할 수 없습니다.", ex);
        }
    }

    public record AdminSession(String token, String csrfToken, AdminPrincipal principal, Instant expiresAt) {
    }
}
