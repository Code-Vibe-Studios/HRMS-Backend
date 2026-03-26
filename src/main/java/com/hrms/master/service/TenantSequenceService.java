package com.hrms.master.service;

import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.master.entity.TenantSequenceEntity;
import com.hrms.master.repository.TenantSequenceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TenantSequenceService {

    private final TenantSequenceRepository tenantSequenceRepository;

    @Transactional(transactionManager = "masterTransactionManager")
    public long nextUserSequence(UUID tenantId) {
        TenantSequenceEntity sequence = tenantSequenceRepository.findByTenantIdForUpdate(tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Tenant sequence not initialized"));

        long next = sequence.getLastSequence() + 1;
        sequence.setLastSequence(next);
        tenantSequenceRepository.save(sequence);
        return next;
    }

    @Transactional(transactionManager = "masterTransactionManager")
    public long reserveUserSequences(UUID tenantId, int count) {
        if (count <= 0) {
            throw new IllegalArgumentException("count must be greater than 0");
        }

        TenantSequenceEntity sequence = tenantSequenceRepository.findByTenantIdForUpdate(tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Tenant sequence not initialized"));

        long start = sequence.getLastSequence() + 1;
        sequence.setLastSequence(sequence.getLastSequence() + count);
        tenantSequenceRepository.save(sequence);
        return start;
    }
}
