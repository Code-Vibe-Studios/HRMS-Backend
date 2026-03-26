package com.hrms.modules.attendance.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(
        name = "attendance_summary",
        uniqueConstraints = @UniqueConstraint(name = "uq_attendance_summary_user_month", columnNames = {"user_id", "month"})
)
public class AttendanceSummaryEntity {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36, nullable = false, updatable = false)
    private UUID id;

    @Column(name = "user_id", length = 64, nullable = false)
    private String userId;

    @Column(name = "month", nullable = false)
    private LocalDate month;

    @Column(name = "present_count", nullable = false)
    private Integer presentCount;

    @Column(name = "absent_count", nullable = false)
    private Integer absentCount;

    @Column(name = "half_day_count", nullable = false)
    private Integer halfDayCount;

    @Column(name = "total_count", nullable = false)
    private Integer totalCount;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "batch_id", length = 36, nullable = false)
    private UUID batchId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    public void prePersist() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = Instant.now();
    }
}
