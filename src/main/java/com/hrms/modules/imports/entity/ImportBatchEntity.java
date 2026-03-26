package com.hrms.modules.imports.entity;

import com.hrms.modules.imports.model.ImportBatchStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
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
import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(
        name = "import_batches",
        uniqueConstraints = @UniqueConstraint(name = "uq_import_batches_tenant_checksum", columnNames = {"tenant_id", "file_checksum"})
)
public class ImportBatchEntity {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36, nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "tenant_id", length = 36, nullable = false)
    private UUID tenantId;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Column(name = "file_checksum", nullable = false, length = 64)
    private String fileChecksum;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ImportBatchStatus status;

    @Column(name = "total_rows", nullable = false)
    private Integer totalRows;

    @Column(name = "unique_user_count", nullable = false)
    private Integer uniqueUserCount;

    @Column(name = "created_user_count", nullable = false)
    private Integer createdUserCount;

    @Column(name = "reused_user_count", nullable = false)
    private Integer reusedUserCount;

    @Column(name = "attendance_record_count", nullable = false)
    private Integer attendanceRecordCount;

    @Column(name = "leave_ledger_record_count", nullable = false)
    private Integer leaveLedgerRecordCount;

    @Column(name = "error_count", nullable = false)
    private Integer errorCount;

    @Column(name = "failure_message", length = 500)
    private String failureMessage;

    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private Instant uploadedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @PrePersist
    public void prePersist() {
        if (uploadedAt == null) {
            uploadedAt = Instant.now();
        }
        if (status == null) {
            status = ImportBatchStatus.VALIDATING;
        }
        if (totalRows == null) {
            totalRows = 0;
        }
        if (uniqueUserCount == null) {
            uniqueUserCount = 0;
        }
        if (createdUserCount == null) {
            createdUserCount = 0;
        }
        if (reusedUserCount == null) {
            reusedUserCount = 0;
        }
        if (attendanceRecordCount == null) {
            attendanceRecordCount = 0;
        }
        if (leaveLedgerRecordCount == null) {
            leaveLedgerRecordCount = 0;
        }
        if (errorCount == null) {
            errorCount = 0;
        }
    }
}
