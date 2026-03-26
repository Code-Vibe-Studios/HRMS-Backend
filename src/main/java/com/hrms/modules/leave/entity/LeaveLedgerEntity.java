package com.hrms.modules.leave.entity;

import com.hrms.common.enums.LeaveLedgerReason;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "leave_ledger")
public class LeaveLedgerEntity {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36, nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "tenant_id", length = 36, nullable = false)
    private UUID tenantId;

    @Column(name = "user_id", length = 64, nullable = false)
    private String userId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "leave_type_id", length = 36, nullable = false)
    private UUID leaveTypeId;

    @Column(name = "change_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal changeValue;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private LeaveLedgerReason reason;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "batch_id", length = 36)
    private UUID batchId;

    @Column(name = "reference_id", length = 64)
    private String referenceId;

    @Column(name = "import_month")
    private LocalDate importMonth;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
