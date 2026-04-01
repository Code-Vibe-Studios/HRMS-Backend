package com.hrms.modules.imports.service;

import com.hrms.common.exception.ApiException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.common.enums.Role;
import com.hrms.master.entity.TenantEntity;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.TenantRepository;
import com.hrms.master.repository.UserRepository;
import com.hrms.modules.imports.model.CreatedImportedUser;
import com.hrms.modules.imports.model.ImportedUserUpsertResult;
import com.hrms.modules.imports.model.UserImportRecord;
import com.hrms.modules.user.service.PasswordGenerator;
import com.hrms.modules.user.service.ProvisionedUser;
import com.hrms.modules.user.service.UserProvisioningRequest;
import com.hrms.modules.user.service.UserProvisioningService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class BulkImportUserUpsertService {

    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;
    private final UserProvisioningService userProvisioningService;
    private final PasswordGenerator passwordGenerator;
    private final TransactionTemplate masterTransactionTemplate;

    public BulkImportUserUpsertService(
            UserRepository userRepository,
            TenantRepository tenantRepository,
            UserProvisioningService userProvisioningService,
            PasswordGenerator passwordGenerator,
            @Qualifier("masterTransactionManager") PlatformTransactionManager masterTransactionManager
    ) {
        this.userRepository = userRepository;
        this.tenantRepository = tenantRepository;
        this.userProvisioningService = userProvisioningService;
        this.passwordGenerator = passwordGenerator;
        this.masterTransactionTemplate = new TransactionTemplate(masterTransactionManager);
    }

    public ImportedUserUpsertResult upsertUsers(
            UUID tenantId,
            String tenantDatabaseName,
            Role actorRole,
            Map<String, UserImportRecord> userRecordsByEmail
    ) {
        ImportedUserUpsertResult result = masterTransactionTemplate.execute(
                status -> persistUsers(tenantId, tenantDatabaseName, actorRole, userRecordsByEmail)
        );
        if (result == null) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to upsert imported users");
        }
        return result;
    }

    private ImportedUserUpsertResult persistUsers(
            UUID tenantId,
            String tenantDatabaseName,
            Role actorRole,
            Map<String, UserImportRecord> userRecordsByEmail
    ) {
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
        Set<String> generatedPasswords = new HashSet<>();
        if (!newUserRecords.isEmpty()) {
            for (UserImportRecord record : newUserRecords) {
                String generatedPassword = passwordGenerator.generatePassword(generatedPasswords);
                generatedPasswords.add(generatedPassword);
                try {
                    ProvisionedUser provisionedUser = userProvisioningService.createUser(new UserProvisioningRequest(
                            tenantId,
                            tenant.getTenantCode(),
                            tenantDatabaseName,
                            actorRole,
                            record.email(),
                            record.fullName(),
                            generatedPassword,
                            record.role(),
                            record.joiningDate(),
                            record.designation()
                    ), true);
                    newUsers.add(provisionedUser.user());
                } catch (DataIntegrityViolationException exception) {
                    throw new ApiException(
                            HttpStatus.CONFLICT,
                            "One or more users could not be imported because the email already exists"
                    );
                }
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
}
