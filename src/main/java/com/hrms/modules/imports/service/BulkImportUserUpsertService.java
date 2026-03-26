package com.hrms.modules.imports.service;

import com.hrms.common.exception.ApiException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.master.entity.TenantEntity;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.TenantRepository;
import com.hrms.master.repository.UserRepository;
import com.hrms.master.service.TenantSequenceService;
import com.hrms.modules.imports.model.CreatedImportedUser;
import com.hrms.modules.imports.model.ImportedUserUpsertResult;
import com.hrms.modules.imports.model.UserImportRecord;
import com.hrms.modules.leave.service.LeaveBalanceProvisioningService;
import com.hrms.tenant.TenantContext;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class BulkImportUserUpsertService {

    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijkmnopqrstuvwxyz";
    private static final String DIGITS = "23456789";
    private static final String SPECIAL = "@#$%&*!";
    private static final String ALL = UPPER + LOWER + DIGITS + SPECIAL;

    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;
    private final TenantSequenceService tenantSequenceService;
    private final PasswordEncoder passwordEncoder;
    private final LeaveBalanceProvisioningService leaveBalanceProvisioningService;
    private final TransactionTemplate masterTransactionTemplate;

    public BulkImportUserUpsertService(
            UserRepository userRepository,
            TenantRepository tenantRepository,
            TenantSequenceService tenantSequenceService,
            PasswordEncoder passwordEncoder,
            LeaveBalanceProvisioningService leaveBalanceProvisioningService,
            @Qualifier("masterTransactionManager") PlatformTransactionManager masterTransactionManager
    ) {
        this.userRepository = userRepository;
        this.tenantRepository = tenantRepository;
        this.tenantSequenceService = tenantSequenceService;
        this.passwordEncoder = passwordEncoder;
        this.leaveBalanceProvisioningService = leaveBalanceProvisioningService;
        this.masterTransactionTemplate = new TransactionTemplate(masterTransactionManager);
    }

    public ImportedUserUpsertResult upsertUsers(
            UUID tenantId,
            String tenantDatabaseName,
            Map<String, UserImportRecord> userRecordsByEmail
    ) {
        ImportedUserUpsertResult result = masterTransactionTemplate.execute(status -> persistUsers(tenantId, userRecordsByEmail));
        if (result == null) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to upsert imported users");
        }
        provisionBalances(tenantDatabaseName, tenantId, result.createdUsers());
        return result;
    }

    private ImportedUserUpsertResult persistUsers(UUID tenantId, Map<String, UserImportRecord> userRecordsByEmail) {
        if (userRecordsByEmail.isEmpty()) {
            return new ImportedUserUpsertResult(Map.of(), List.of(), 0, 0);
        }

        TenantEntity tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Tenant not found"));

        Map<String, UserEntity> existingUsersByEmail = userRepository.findAllByTenantIdAndEmailIn(tenantId, userRecordsByEmail.keySet())
                .stream()
                .collect(LinkedHashMap::new, (map, user) -> map.put(user.getEmail().toLowerCase(), user), Map::putAll);

        List<UserImportRecord> newUserRecords = userRecordsByEmail.values()
                .stream()
                .filter(record -> !existingUsersByEmail.containsKey(record.email()))
                .toList();

        List<UserEntity> newUsers = new ArrayList<>();
        if (!newUserRecords.isEmpty()) {
            long nextSequence = tenantSequenceService.reserveUserSequences(tenantId, newUserRecords.size());
            SecureRandom random = new SecureRandom();

            for (int index = 0; index < newUserRecords.size(); index++) {
                UserImportRecord record = newUserRecords.get(index);
                newUsers.add(UserEntity.builder()
                        .id(buildUserId(tenant.getTenantCode(), nextSequence + index))
                        .email(record.email())
                        .fullName(record.fullName())
                        .password(passwordEncoder.encode(generateTemporaryPassword(random)))
                        .tenantId(tenantId)
                        .role(record.role())
                        .designation(record.designation())
                        .joiningDate(record.joiningDate())
                        .isFirstLogin(true)
                        .mustChangePassword(true)
                        .build());
            }

            try {
                userRepository.saveAll(newUsers);
            } catch (DataIntegrityViolationException exception) {
                throw new ApiException(HttpStatus.CONFLICT, "One or more users could not be imported because the email already exists");
            }
        }

        Map<String, String> userIdsByEmail = new LinkedHashMap<>();
        userRecordsByEmail.keySet().forEach(email -> {
            UserEntity existing = existingUsersByEmail.get(email);
            if (existing != null) {
                userIdsByEmail.put(email, existing.getId());
            }
        });
        newUsers.forEach(user -> userIdsByEmail.put(user.getEmail(), user.getId()));

        List<CreatedImportedUser> createdUsers = newUsers.stream()
                .map(user -> new CreatedImportedUser(user.getId(), user.getJoiningDate()))
                .toList();

        return new ImportedUserUpsertResult(
                userIdsByEmail,
                createdUsers,
                newUsers.size(),
                userRecordsByEmail.size() - newUsers.size()
        );
    }

    private void provisionBalances(String tenantDatabaseName, UUID tenantId, List<CreatedImportedUser> createdUsers) {
        if (createdUsers == null || createdUsers.isEmpty()) {
            return;
        }

        String previousTenant = TenantContext.getCurrentTenant();
        try {
            if (tenantDatabaseName != null && !tenantDatabaseName.isBlank()) {
                TenantContext.setCurrentTenant(tenantDatabaseName);
            }

            for (CreatedImportedUser createdUser : createdUsers) {
                leaveBalanceProvisioningService.provisionBalancesForUser(
                        tenantId,
                        createdUser.userId(),
                        createdUser.joiningDate()
                );
            }
        } finally {
            if (previousTenant != null && !previousTenant.isBlank()) {
                TenantContext.setCurrentTenant(previousTenant);
            } else {
                TenantContext.clear();
            }
        }
    }

    private String buildUserId(String tenantCode, long sequence) {
        return tenantCode + "-" + String.format("%04d", sequence);
    }

    private String generateTemporaryPassword(SecureRandom random) {
        StringBuilder password = new StringBuilder()
                .append(randomChar(random, UPPER))
                .append(randomChar(random, LOWER))
                .append(randomChar(random, DIGITS))
                .append(randomChar(random, SPECIAL));

        while (password.length() < 12) {
            password.append(randomChar(random, ALL));
        }

        char[] chars = password.toString().toCharArray();
        for (int index = chars.length - 1; index > 0; index--) {
            int swapIndex = random.nextInt(index + 1);
            char temp = chars[index];
            chars[index] = chars[swapIndex];
            chars[swapIndex] = temp;
        }
        return new String(chars);
    }

    private char randomChar(SecureRandom random, String source) {
        return source.charAt(random.nextInt(source.length()));
    }
}
