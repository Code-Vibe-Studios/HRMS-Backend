package com.hrms.modules.leave.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface LeaveLedgerQueryRepository {

    Page<LeaveLedgerQueryRow> searchLedger(LeaveLedgerQueryCriteria criteria, Pageable pageable);
}
