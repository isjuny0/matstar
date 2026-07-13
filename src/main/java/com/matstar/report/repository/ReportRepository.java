package com.matstar.report.repository;

import com.matstar.report.domain.ReportTargetType;
import com.matstar.report.entity.ReportEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportRepository extends JpaRepository<ReportEntity, Long> {

    boolean existsByReporterIdAndTargetTypeAndTargetId(Long reporterId, ReportTargetType targetType, Long targetId);

    long deleteByReporterId(Long reporterId);
}
