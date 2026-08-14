package com.matstar.report.repository;

import com.matstar.report.domain.ReportTargetType;
import com.matstar.report.entity.ReportEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;

public interface ReportRepository extends JpaRepository<ReportEntity, Long> {

    boolean existsByReporterIdAndTargetTypeAndTargetId(Long reporterId, ReportTargetType targetType, Long targetId);

    long deleteByReporterId(Long reporterId);

    long deleteByTargetTypeAndTargetId(ReportTargetType targetType, Long targetId);

    long deleteByTargetTypeAndTargetIdIn(ReportTargetType targetType, Collection<Long> targetIds);
}
