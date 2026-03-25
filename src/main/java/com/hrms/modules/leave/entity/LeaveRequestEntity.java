package com.hrms.modules.leave.entity;

import com.hrms.common.enums.LeaveStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "leave_requests")
public class LeaveRequestEntity {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36, nullable = false, updatable = false)
    private UUID id;

    @Column(name = "user_id", length = 64, nullable = false)
    private String userId;

    @Column(name = "assigned_to_user_id", length = 64, nullable = false)
    private String assignedToUserId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "leave_type_id", length = 36, nullable = false)
    private UUID leaveTypeId;

    @Column(name = "from_date", nullable = false)
    private LocalDate fromDate;

    @Column(name = "to_date", nullable = false)
    private LocalDate toDate;

    @Column(name = "days_requested", nullable = false)
    private Integer daysRequested;

    @Column(name = "is_lop", nullable = false)
    private boolean lop;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LeaveStatus status;
}
