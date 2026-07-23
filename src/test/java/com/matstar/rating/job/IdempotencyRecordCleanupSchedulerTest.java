package com.matstar.rating.job;

import com.matstar.rating.entity.IdempotencyRecordEntity;
import com.matstar.rating.entity.IdempotencyRecordId;
import com.matstar.rating.repository.IdempotencyRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import com.matstar.support.TestDatabaseCleaner;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("멱등성 레코드 정리 스케줄러")
class IdempotencyRecordCleanupSchedulerTest {

    @Autowired
    private IdempotencyRecordCleanupScheduler idempotencyRecordCleanupScheduler;

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        TestDatabaseCleaner.clean(jdbcTemplate);
    }

    @Test
    @DisplayName("만료된 레코드만 정리한다")
    void cleanupExpiredRecordsDeletesOnlyExpiredRows() {
        // given
        idempotencyRecordRepository.save(new IdempotencyRecordEntity(
                new IdempotencyRecordId(1L, "expired-key"),
                "expired-hash",
                "{}",
                Instant.now().minusSeconds(60)
        ));
        idempotencyRecordRepository.save(new IdempotencyRecordEntity(
                new IdempotencyRecordId(1L, "active-key"),
                "active-hash",
                "{}",
                Instant.now().plusSeconds(3600)
        ));

        // when
        idempotencyRecordCleanupScheduler.cleanupExpiredRecords();

        // then
        assertThat(idempotencyRecordRepository.count()).isEqualTo(1);
        assertThat(idempotencyRecordRepository.findById(new IdempotencyRecordId(1L, "active-key"))).isPresent();
        assertThat(idempotencyRecordRepository.findById(new IdempotencyRecordId(1L, "expired-key"))).isEmpty();
    }
}
