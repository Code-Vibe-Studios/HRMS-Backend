package com.hrms.modules.leave.repository;

import com.hrms.modules.leave.entity.LeaveLedgerEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LeaveLedgerRepository extends JpaRepository<LeaveLedgerEntity, UUID>, LeaveLedgerQueryRepository {

    Optional<LeaveLedgerEntity> findByUserIdAndLeaveTypeIdAndImportMonthAndReason(
            String userId,
            UUID leaveTypeId,
            LocalDate importMonth,
            com.hrms.common.enums.LeaveLedgerReason reason
    );

    List<LeaveLedgerEntity> findAllByUserIdInAndLeaveTypeIdIn(Collection<String> userIds, Collection<UUID> leaveTypeIds);

    List<LeaveLedgerEntity> findAllByUserIdInAndLeaveTypeIdAndImportMonthInAndReason(
            Collection<String> userIds,
            UUID leaveTypeId,
            Collection<LocalDate> importMonths,
            com.hrms.common.enums.LeaveLedgerReason reason
    );
}
