package com.matstar.auth.token.job;

import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.profile.entity.ProfileStatus;
import com.matstar.auth.profile.repository.ProfileRepository;
import com.matstar.auth.token.entity.RefreshTokenEntity;
import com.matstar.auth.token.repository.RefreshTokenRepository;
import com.matstar.support.TestDatabaseCleaner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("refresh token 정리 스케줄러")
class RefreshTokenCleanupSchedulerTest {

    @Autowired
    private RefreshTokenCleanupScheduler refreshTokenCleanupScheduler;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    @Test
    @DisplayName("24시간보다 오래 만료되거나 철회된 token만 정리한다")
    void cleanupExpiredOrRevokedTokensDeletesOnlyStaleTokens() {
        // given
        ProfileEntity profile = profileRepository.save(new ProfileEntity("정리 대상", null, ProfileStatus.ACTIVE));
        Instant now = Instant.now();
        RefreshTokenEntity expiredToken = saveToken(profile, "expired", now.minus(Duration.ofHours(25)));
        RefreshTokenEntity revokedToken = new RefreshTokenEntity(
                profile,
                "KAKAO",
                "revoked",
                now.plus(Duration.ofDays(1))
        );
        revokedToken.revoke(now.minus(Duration.ofHours(25)));
        refreshTokenRepository.save(revokedToken);

        RefreshTokenEntity activeToken = saveToken(profile, "active", now.plus(Duration.ofDays(1)));
        RefreshTokenEntity recentlyRevokedToken = new RefreshTokenEntity(
                profile,
                "KAKAO",
                "recently-revoked",
                now.plus(Duration.ofDays(1))
        );
        recentlyRevokedToken.revoke(now.minus(Duration.ofHours(23)));
        refreshTokenRepository.save(recentlyRevokedToken);

        // when
        refreshTokenCleanupScheduler.cleanupExpiredOrRevokedTokens();

        // then
        assertThat(refreshTokenRepository.findById(expiredToken.getId())).isEmpty();
        assertThat(refreshTokenRepository.findById(revokedToken.getId())).isEmpty();
        assertThat(refreshTokenRepository.findById(activeToken.getId())).isPresent();
        assertThat(refreshTokenRepository.findById(recentlyRevokedToken.getId())).isPresent();
    }

    private RefreshTokenEntity saveToken(ProfileEntity profile, String tokenHash, Instant expiresAt) {
        return refreshTokenRepository.save(new RefreshTokenEntity(profile, "KAKAO", tokenHash, expiresAt));
    }
}
