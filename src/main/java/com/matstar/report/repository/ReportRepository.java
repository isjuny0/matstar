package com.matstar.report.repository;

import com.matstar.report.domain.ReportTargetType;
import com.matstar.report.domain.ReportStatus;
import com.matstar.report.entity.ReportEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReportRepository extends JpaRepository<ReportEntity, Long> {

    boolean existsByReporterIdAndTargetTypeAndTargetId(Long reporterId, ReportTargetType targetType, Long targetId);

    long deleteByReporterId(Long reporterId);

    long deleteByTargetTypeAndTargetId(ReportTargetType targetType, Long targetId);

    long deleteByTargetTypeAndTargetIdIn(ReportTargetType targetType, Collection<Long> targetIds);

    List<ReportEntity> findAllByOrderByCreatedAtAscIdAsc(Pageable pageable);

    List<ReportEntity> findByStatusOrderByCreatedAtAscIdAsc(ReportStatus status, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select report from ReportEntity report where report.id = :reportId")
    Optional<ReportEntity> findByIdForUpdate(@Param("reportId") Long reportId);
}
