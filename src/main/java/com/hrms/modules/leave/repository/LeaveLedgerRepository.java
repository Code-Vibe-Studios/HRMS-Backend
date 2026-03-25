package com.hrms.modules.leave.repository;

import com.hrms.modules.leave.entity.LeaveLedgerEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface LeaveLedgerRepository extends JpaRepository<LeaveLedgerEntity, UUID>, LeaveLedgerQueryRepository {
}
