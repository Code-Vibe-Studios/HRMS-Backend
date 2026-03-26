package com.hrms.modules.attendance.repository;

import com.hrms.modules.attendance.entity.AttendanceSummaryEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AttendanceSummaryRepository extends JpaRepository<AttendanceSummaryEntity, UUID> {

    Optional<AttendanceSummaryEntity> findByUserIdAndMonth(String userId, LocalDate month);

    List<AttendanceSummaryEntity> findAllByUserIdInAndMonth(Collection<String> userIds, LocalDate month);

    List<AttendanceSummaryEntity> findAllByMonthAndUserIdIn(LocalDate month, Collection<String> userIds);

    List<AttendanceSummaryEntity> findAllByUserIdInAndMonthIn(Collection<String> userIds, Collection<LocalDate> months);
}
