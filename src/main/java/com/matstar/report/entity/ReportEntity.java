package com.matstar.report.entity;

import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.auth.admin.entity.AdminUserEntity;
import com.matstar.report.domain.ReportStatus;
import com.matstar.report.domain.ReportTargetType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(
        name = "reports",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_reports_reporter_target", columnNames = {"reporter_id", "target_type", "target_id"})
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReportEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reporter_id", nullable = false)
    private ProfileEntity reporter;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 30)
    private ReportTargetType targetType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Column(nullable = false, length = 80)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ReportStatus status;

    @Column(name = "target_snapshot", nullable = false, columnDefinition = "TEXT")
    private String targetSnapshot;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resolved_by_admin_id")
    private AdminUserEntity resolvedByAdmin;

    @Column(name = "resolution_note", length = 500)
    private String resolutionNote;

    public ReportEntity(
            ProfileEntity reporter,
            ReportTargetType targetType,
            Long targetId,
            String reason,
            String targetSnapshot
    ) {
        this.reporter = reporter;
        this.targetType = targetType;
        this.targetId = targetId;
        this.reason = reason;
        this.targetSnapshot = targetSnapshot;
        this.status = ReportStatus.PENDING;
    }

    @PrePersist
    void prePersist() {
        if (status == null) {
            status = ReportStatus.PENDING;
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public void startReview() {
        if (status != ReportStatus.PENDING) {
            throw new IllegalStateException("대기 중인 신고만 검토를 시작할 수 있습니다.");
        }
        status = ReportStatus.REVIEWING;
    }

    public void resolve(ReportStatus status, AdminUserEntity adminUser, String resolutionNote, Instant resolvedAt) {
        if (this.status != ReportStatus.PENDING && this.status != ReportStatus.REVIEWING) {
            throw new IllegalStateException("종료된 신고는 변경할 수 없습니다.");
        }
        if (status != ReportStatus.RESOLVED && status != ReportStatus.DISMISSED) {
            throw new IllegalArgumentException("종료 상태만 처리할 수 있습니다.");
        }
        this.status = status;
        this.resolvedByAdmin = adminUser;
        this.resolutionNote = resolutionNote;
        this.resolvedAt = resolvedAt;
    }
}
