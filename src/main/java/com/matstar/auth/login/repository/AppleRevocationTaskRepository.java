package com.matstar.auth.login.repository;

import com.matstar.auth.login.entity.AppleRevocationTaskEntity;
import com.matstar.auth.login.entity.AppleRevocationTaskStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AppleRevocationTaskRepository extends JpaRepository<AppleRevocationTaskEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select task from AppleRevocationTaskEntity task where task.id = :taskId")
    Optional<AppleRevocationTaskEntity> findByIdForUpdate(@Param("taskId") Long taskId);

    @Query("""
            select task.id
              from AppleRevocationTaskEntity task
             where task.status = :status
               and task.nextAttemptAt <= :now
             order by task.id
            """)
    List<Long> findIdsReadyForProcessing(
            @Param("status") AppleRevocationTaskStatus status,
            @Param("now") Instant now,
            Pageable pageable
    );

    @Query("""
            select task
              from AppleRevocationTaskEntity task
             where task.status = :status
               and task.processingUntil < :now
            """)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<AppleRevocationTaskEntity> findExpiredProcessingTasksForUpdate(
            @Param("status") AppleRevocationTaskStatus status,
            @Param("now") Instant now
    );
}
