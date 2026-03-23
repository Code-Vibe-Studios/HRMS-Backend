package com.hrms.modules.leave.service;

import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TenantUserLookupService {

    private final UserRepository userRepository;

    @Transactional(readOnly = true, transactionManager = "masterTransactionManager")
    public UserEntity getTenantUser(String userId, UUID tenantId) {
        return userRepository.findByIdAndTenantId(userId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found in tenant"));
    }
}
