package com.matstar.report.repository;

import com.matstar.report.domain.ReportTargetType;
import com.matstar.report.entity.ReportEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ReportRepository extends JpaRepository<ReportEntity, Long> {

    boolean existsByReporterIdAndTargetTypeAndTargetId(Long reporterId, ReportTargetType targetType, Long targetId);

    @Query("""
            select report.targetId
            from ReportEntity report
            where report.reporter.id = :reporterId
              and report.targetType = :targetType
            """)
    List<Long> findTargetIdsByReporterIdAndTargetType(
            @Param("reporterId") Long reporterId,
            @Param("targetType") ReportTargetType targetType
    );
}
