package com.hrms.modules.leave.service;

import com.hrms.auth.security.AuthenticatedUser;
import com.hrms.auth.security.SecurityUtils;
import com.hrms.common.enums.AccrualType;
import com.hrms.common.enums.Role;
import com.hrms.common.exception.ApiException;
import com.hrms.common.exception.ResourceNotFoundException;
import com.hrms.master.entity.TenantEntity;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.TenantRepository;
import com.hrms.master.repository.UserRepository;
import com.hrms.modules.leave.dto.CreateLeavePolicyRequest;
import com.hrms.modules.leave.dto.LeavePolicyResponse;
import com.hrms.modules.leave.dto.UpdateLeavePolicyRequest;
import com.hrms.modules.leave.entity.LeaveBalanceEntity;
import com.hrms.modules.leave.entity.LeavePolicyEntity;
import com.hrms.modules.leave.entity.LeaveTypeEntity;
import com.hrms.modules.leave.repository.LeaveBalanceRepository;
import com.hrms.modules.leave.repository.LeavePolicyRepository;
import com.hrms.modules.leave.repository.LeaveTypeRepository;
import com.hrms.tenant.TenantContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static com.hrms.modules.leave.util.LeaveDecimalUtils.ZERO;
import static com.hrms.modules.leave.util.LeaveDecimalUtils.decimal;
import static com.hrms.modules.leave.util.LeaveDecimalUtils.maxZero;
import static com.hrms.modules.leave.util.LeaveDecimalUtils.scale;

@Slf4j
@Service
public class LeavePolicyService {

    private final LeavePolicyRepository leavePolicyRepository;
    private final LeaveTypeRepository leaveTypeRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final TenantRepository tenantRepository;
    private final UserRepository userRepository;
    private final LeaveBalanceProvisioningService leaveBalanceProvisioningService;
    private final LeaveLedgerWriteService leaveLedgerWriteService;
    private final TransactionTemplate tenantTransactionTemplate;

    public LeavePolicyService(
            LeavePolicyRepository leavePolicyRepository,
            LeaveTypeRepository leaveTypeRepository,
            LeaveBalanceRepository leaveBalanceRepository,
            TenantRepository tenantRepository,
            UserRepository userRepository,
            LeaveBalanceProvisioningService leaveBalanceProvisioningService,
            LeaveLedgerWriteService leaveLedgerWriteService,
            @Qualifier("tenantTransactionManager") PlatformTransactionManager tenantTransactionManager
    ) {
        this.leavePolicyRepository = leavePolicyRepository;
        this.leaveTypeRepository = leaveTypeRepository;
        this.leaveBalanceRepository = leaveBalanceRepository;
        this.tenantRepository = tenantRepository;
        this.userRepository = userRepository;
        this.leaveBalanceProvisioningService = leaveBalanceProvisioningService;
        this.leaveLedgerWriteService = leaveLedgerWriteService;
        this.tenantTransactionTemplate = new TransactionTemplate(tenantTransactionManager);
    }

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public List<LeavePolicyResponse> getLeavePolicies() {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        UUID tenantId = requireTenant(actor);

        List<LeavePolicyEntity> policies = leavePolicyRepository.findAllByTenantIdOrderByCreatedAtDesc(tenantId);
        Map<UUID, String> leaveTypeNames = leaveTypeRepository.findAllById(
                        policies.stream().map(LeavePolicyEntity::getLeaveTypeId).distinct().toList()
                ).stream()
                .collect(Collectors.toMap(LeaveTypeEntity::getId, LeaveTypeEntity::getName, (left, right) -> left));

        return policies.stream()
                .map(policy -> toResponse(policy, leaveTypeNames.getOrDefault(policy.getLeaveTypeId(), "UNKNOWN")))
                .toList();
    }

    @Transactional(transactionManager = "tenantTransactionManager")
    public LeavePolicyResponse createLeavePolicy(CreateLeavePolicyRequest request) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        UUID tenantId = requireTenantAdmin(actor);

        LeaveTypeEntity leaveType = leaveTypeRepository.findById(request.leaveTypeId())
                .orElseThrow(() -> new ResourceNotFoundException("Leave type not found"));

        leavePolicyRepository.findByTenantIdAndLeaveTypeId(tenantId, request.leaveTypeId())
                .ifPresent(existing -> {
                    throw new ApiException(HttpStatus.CONFLICT, "Leave policy already exists for this leave type");
                });

        LeavePolicyEntity saved;
        try {
            saved = leavePolicyRepository.save(LeavePolicyEntity.builder()
                    .id(UUID.randomUUID())
                    .tenantId(tenantId)
                    .leaveTypeId(request.leaveTypeId())
                    .accrualType(request.accrualType())
                    .accrualRate(request.accrualRate())
                    .maxCarryForward(request.maxCarryForward())
                    .allowNegative(Boolean.TRUE.equals(request.allowNegative()))
                    .probationMonths(request.probationMonths())
                    .build());
        } catch (DataIntegrityViolationException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "Leave policy already exists for this leave type");
        }

        List<UserEntity> tenantUsers = userRepository.findAllByTenantId(tenantId);
        leaveBalanceProvisioningService.provisionBalancesForExistingUsers(tenantId, leaveType);
        recalculateLeaveBalances(saved, tenantUsers, LocalDate.now(), saved.getId().toString());
        return toResponse(saved, leaveType.getName());
    }

    public LeavePolicyResponse updateLeavePolicy(UUID policyId, UpdateLeavePolicyRequest request) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        UUID tenantId = requireTenantAdmin(actor);
        List<UserEntity> tenantUsers = userRepository.findAllByTenantId(tenantId);
        LocalDate asOfDate = LocalDate.now();

        LeavePolicyResponse response = tenantTransactionTemplate.execute(status -> {
            LeavePolicyEntity existing = leavePolicyRepository.findByIdAndTenantId(policyId, tenantId)
                    .orElseThrow(() -> new ResourceNotFoundException("Leave policy not found"));

            LeaveTypeEntity leaveType = leaveTypeRepository.findById(request.leaveTypeId())
                    .orElseThrow(() -> new ResourceNotFoundException("Leave type not found"));

            Optional<LeavePolicyEntity> duplicate = leavePolicyRepository.findByTenantIdAndLeaveTypeId(tenantId, request.leaveTypeId());
            if (duplicate.isPresent() && !duplicate.get().getId().equals(policyId)) {
                throw new ApiException(HttpStatus.CONFLICT, "Leave policy already exists for this leave type");
            }

            existing.setLeaveTypeId(request.leaveTypeId());
            existing.setAccrualType(request.accrualType());
            existing.setAccrualRate(request.accrualRate());
            existing.setMaxCarryForward(request.maxCarryForward());
            existing.setAllowNegative(Boolean.TRUE.equals(request.allowNegative()));
            existing.setProbationMonths(request.probationMonths());

            LeavePolicyEntity saved;
            try {
                saved = leavePolicyRepository.save(existing);
            } catch (DataIntegrityViolationException exception) {
                throw new ApiException(HttpStatus.CONFLICT, "Leave policy already exists for this leave type");
            }

            recalculateLeaveBalances(saved, tenantUsers, asOfDate, saved.getId().toString());
            return toResponse(saved, leaveType.getName());
        });

        if (response == null) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to update leave policy");
        }

        return response;
    }

    @Transactional(readOnly = true, transactionManager = "tenantTransactionManager")
    public boolean validateLeaveRequest(UserEntity user, UUID leaveTypeId, int daysRequested) {
        if (user.getTenantId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "User does not belong to a tenant");
        }

        LeavePolicyEntity policy = leavePolicyRepository.findByTenantIdAndLeaveTypeId(user.getTenantId(), leaveTypeId)
                .orElse(null);
        LeaveBalanceEntity balance = leaveBalanceRepository.findByUserIdAndLeaveTypeId(user.getId(), leaveTypeId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Leave balance not initialized for user"));

        if (policy == null) {
            if (scale(balance.getRemaining()).compareTo(decimal(daysRequested)) < 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Insufficient leave balance");
            }
            return false;
        }

        if (isInProbation(user, policy, LocalDate.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Leave application is not allowed during probation");
        }

        boolean lop = scale(balance.getRemaining()).compareTo(decimal(daysRequested)) < 0;
        if (lop && !policy.isAllowNegative()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Insufficient leave balance");
        }

        return lop;
    }

    @Transactional(transactionManager = "tenantTransactionManager", propagation = Propagation.MANDATORY)
    public boolean consumeApprovedLeaveInCurrentTransaction(
            String userId,
            UUID leaveTypeId,
            int daysRequested,
            UUID tenantId,
            String referenceId
    ) {
        LeaveBalanceEntity balance = leaveBalanceRepository.findByUserIdAndLeaveTypeIdForUpdate(userId, leaveTypeId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Leave balance not initialized for user"));

        LeavePolicyEntity policy = leavePolicyRepository.findByTenantIdAndLeaveTypeId(tenantId, leaveTypeId)
                .orElse(null);

        boolean lop = scale(balance.getRemaining()).compareTo(decimal(daysRequested)) < 0;
        if ((policy == null || !policy.isAllowNegative()) && lop) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Insufficient leave balance");
        }

        leaveLedgerWriteService.applyApprovedLeave(balance, tenantId, daysRequested, referenceId);
        return policy != null && policy.isAllowNegative() && lop;
    }

    public void applyAccrual() {
        LocalDate asOfDate = LocalDate.now();

        for (TenantEntity tenant : tenantRepository.findAll()) {
            processTenantPolicyJob(tenant, users -> applyAccrualForTenant(tenant.getId(), users, asOfDate));
        }
    }

    public void applyCarryForward() {
        LocalDate asOfDate = LocalDate.now();
        if (asOfDate.getMonthValue() != 1) {
            log.debug("Skipping carry-forward run because current date {} is outside January", asOfDate);
            return;
        }

        for (TenantEntity tenant : tenantRepository.findAll()) {
            processTenantPolicyJob(tenant, users -> applyCarryForwardForTenant(tenant.getId(), users, asOfDate));
        }
    }

    public boolean isInProbation(UserEntity user, LeavePolicyEntity policy, LocalDate asOfDate) {
        if (policy == null || policy.getProbationMonths() == null || policy.getProbationMonths() <= 0) {
            return false;
        }

        LocalDate joiningDate = user.getJoiningDate();
        if (joiningDate == null || joiningDate.isAfter(asOfDate)) {
            return true;
        }

        long completedMonths = ChronoUnit.MONTHS.between(joiningDate, asOfDate);
        return completedMonths < policy.getProbationMonths();
    }

    private void applyAccrualForTenant(UUID tenantId, List<UserEntity> users, LocalDate asOfDate) {
        List<LeavePolicyEntity> policies = leavePolicyRepository.findAllByTenantIdAndAccrualType(tenantId, AccrualType.MONTHLY)
                .stream()
                .filter(policy -> policy.getAccrualRate() != null && policy.getAccrualRate() > 0)
                .toList();

        if (users.isEmpty() || policies.isEmpty()) {
            return;
        }

        LocalDate accrualDate = asOfDate.withDayOfMonth(1);
        Map<String, UserEntity> usersById = users.stream()
                .collect(Collectors.toMap(UserEntity::getId, user -> user, (left, right) -> left, LinkedHashMap::new));
        Map<String, Map<UUID, LeaveBalanceEntity>> balancesByUserAndType = loadBalances(usersById.keySet().stream().toList(), policies);
        for (UserEntity user : usersById.values()) {
            LocalDate joiningDate = resolveJoiningDate(user);
            if (accrualDate.isBefore(joiningDate)) {
                continue;
            }

            Map<UUID, LeaveBalanceEntity> userBalances = balancesByUserAndType.computeIfAbsent(user.getId(), ignored -> new LinkedHashMap<>());
            for (LeavePolicyEntity policy : policies) {
                LeaveBalanceEntity balance = userBalances.get(policy.getLeaveTypeId());
                if (balance == null) {
                    LeaveBalanceEntity initialized = buildPolicyBalanceRecord(user.getId(), policy.getLeaveTypeId(), policy, joiningDate, asOfDate);
                    userBalances.put(policy.getLeaveTypeId(), initialized);
                    saveBalanceWithOpeningLedger(initialized, tenantId, policy.getId().toString());
                    continue;
                }

                if (balance.getLastAccrualOn() != null && !balance.getLastAccrualOn().isBefore(accrualDate)) {
                    continue;
                }

                leaveLedgerWriteService.applyAccrual(
                        balance,
                        tenantId,
                        policy.getAccrualRate(),
                        policy.getId().toString(),
                        accrualDate,
                        balance.getLastCarryForwardYear() == null ? asOfDate.getYear() : balance.getLastCarryForwardYear()
                );
            }
        }
    }

    private void applyCarryForwardForTenant(UUID tenantId, List<UserEntity> users, LocalDate asOfDate) {
        List<LeavePolicyEntity> policies = leavePolicyRepository.findAllByTenantIdOrderByCreatedAtDesc(tenantId);
        if (users.isEmpty() || policies.isEmpty()) {
            return;
        }

        int targetYear = asOfDate.getYear();
        Map<String, UserEntity> usersById = users.stream()
                .collect(Collectors.toMap(UserEntity::getId, user -> user, (left, right) -> left, LinkedHashMap::new));
        Map<String, Map<UUID, LeaveBalanceEntity>> balancesByUserAndType = loadBalances(usersById.keySet().stream().toList(), policies);
        for (UserEntity user : usersById.values()) {
            LocalDate joiningDate = resolveJoiningDate(user);
            Map<UUID, LeaveBalanceEntity> userBalances = balancesByUserAndType.computeIfAbsent(user.getId(), ignored -> new LinkedHashMap<>());

            for (LeavePolicyEntity policy : policies) {
                LeaveBalanceEntity balance = userBalances.get(policy.getLeaveTypeId());
                if (balance == null) {
                    LeaveBalanceEntity initialized = buildPolicyBalanceRecord(user.getId(), policy.getLeaveTypeId(), policy, joiningDate, asOfDate);
                    userBalances.put(policy.getLeaveTypeId(), initialized);
                    saveBalanceWithOpeningLedger(initialized, tenantId, policy.getId().toString());
                    continue;
                }

                if (Integer.valueOf(targetYear).equals(balance.getLastCarryForwardYear())) {
                    continue;
                }

                BigDecimal previousRemaining = scale(balance.getRemaining());
                BigDecimal carryForward = maxZero(scale(balance.getRemaining()))
                        .min(decimal(policy.getMaxCarryForward()));
                balance.setUsed(ZERO);
                balance.setLastCarryForwardYear(targetYear);

                if (policy.getAccrualType() == AccrualType.YEARLY) {
                    BigDecimal total = carryForward.add(decimal(policy.getAccrualRate()));
                    balance.setTotal(total);
                    balance.setRemaining(total);
                    balance.setLastAccrualOn(resolveYearlyAccrualDate(joiningDate, asOfDate));
                } else {
                    balance.setTotal(carryForward);
                    balance.setRemaining(carryForward);
                    balance.setLastAccrualOn(null);
                }

                leaveLedgerWriteService.applyPolicyAdjustment(
                        balance,
                        tenantId,
                        scale(balance.getRemaining()).subtract(previousRemaining),
                        policy.getId().toString()
                );
            }
        }
    }

    private void processTenantPolicyJob(TenantEntity tenant, Consumer<List<UserEntity>> tenantJob) {
        if (tenant.getDatabaseName() == null || tenant.getDatabaseName().isBlank()) {
            log.warn("Skipping leave policy job for tenant {} because tenant database is missing", tenant.getId());
            return;
        }

        List<UserEntity> users = userRepository.findAllByTenantId(tenant.getId());
        if (users.isEmpty()) {
            return;
        }

        String previousTenant = TenantContext.getCurrentTenant();
        try {
            TenantContext.setCurrentTenant(tenant.getDatabaseName());
            tenantTransactionTemplate.executeWithoutResult(status -> tenantJob.accept(users));
        } catch (Exception exception) {
            log.error("Failed to process leave policy job for tenant {}", tenant.getId(), exception);
        } finally {
            restoreTenantContext(previousTenant);
        }
    }

    private void recalculateLeaveBalances(
            LeavePolicyEntity policy,
            List<UserEntity> tenantUsers,
            LocalDate asOfDate,
            String referenceId
    ) {
        if (tenantUsers == null || tenantUsers.isEmpty()) {
            return;
        }

        List<String> userIds = tenantUsers.stream()
                .map(UserEntity::getId)
                .toList();

        Map<String, LeaveBalanceEntity> balancesByUserId = leaveBalanceRepository.findAllByUserIdInAndLeaveTypeIdIn(
                        userIds,
                        List.of(policy.getLeaveTypeId())
                ).stream()
                .collect(Collectors.toMap(LeaveBalanceEntity::getUserId, balance -> balance, (left, right) -> left, LinkedHashMap::new));

        for (UserEntity user : tenantUsers) {
            LeaveBalanceEntity balance = balancesByUserId.get(user.getId());
            LocalDate joiningDate = resolveJoiningDate(user);
            int recalculatedTotal = calculatePolicyAllocation(policy, joiningDate, asOfDate);
            if (balance == null) {
                LeaveBalanceEntity initialized = buildPolicyBalanceRecord(
                        user.getId(),
                        policy.getLeaveTypeId(),
                        policy,
                        joiningDate,
                        asOfDate
                );
                saveBalanceWithOpeningLedger(initialized, policy.getTenantId(), referenceId);
                continue;
            }

            log.info("Recalculating leave balance for user={}, leaveType={}", user.getId(), policy.getLeaveTypeId());

            BigDecimal total = decimal(recalculatedTotal);
            BigDecimal used = scale(balance.getUsed());
            BigDecimal previousRemaining = scale(balance.getRemaining());

            balance.setTotal(total);
            balance.setRemaining(maxZero(total.subtract(used)));
            balance.setLastAccrualOn(resolveLastAccrualOn(policy, joiningDate, asOfDate));
            if (balance.getLastCarryForwardYear() == null) {
                balance.setLastCarryForwardYear(asOfDate.getYear());
            }

            leaveLedgerWriteService.applyPolicyAdjustment(
                    balance,
                    policy.getTenantId(),
                    scale(balance.getRemaining()).subtract(previousRemaining),
                    referenceId
            );
        }
    }

    private Map<String, Map<UUID, LeaveBalanceEntity>> loadBalances(List<String> userIds, List<LeavePolicyEntity> policies) {
        List<UUID> leaveTypeIds = policies.stream().map(LeavePolicyEntity::getLeaveTypeId).distinct().toList();
        return leaveBalanceRepository.findAllByUserIdInAndLeaveTypeIdIn(userIds, leaveTypeIds)
                .stream()
                .collect(Collectors.groupingBy(
                        LeaveBalanceEntity::getUserId,
                        Collectors.toMap(LeaveBalanceEntity::getLeaveTypeId, balance -> balance, (left, right) -> left, LinkedHashMap::new)
                ));
    }

    private LeaveBalanceEntity buildPolicyBalanceRecord(
            String userId,
            UUID leaveTypeId,
            LeavePolicyEntity policy,
            LocalDate joiningDate,
            LocalDate asOfDate
    ) {
        BigDecimal total = decimal(calculatePolicyAllocation(policy, joiningDate, asOfDate));
        return LeaveBalanceEntity.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .leaveTypeId(leaveTypeId)
                .total(total)
                .used(ZERO)
                .remaining(total)
                .lastAccrualOn(resolveLastAccrualOn(policy, joiningDate, asOfDate))
                .lastCarryForwardYear(asOfDate.getYear())
                .build();
    }

    private int calculatePolicyAllocation(LeavePolicyEntity policy, LocalDate joiningDate, LocalDate asOfDate) {
        if (policy.getAccrualRate() == null || policy.getAccrualRate() <= 0 || joiningDate.isAfter(asOfDate)) {
            return 0;
        }

        if (policy.getAccrualType() == AccrualType.YEARLY) {
            return policy.getAccrualRate();
        }

        return countMonthlyAccruals(joiningDate, asOfDate) * policy.getAccrualRate();
    }

    private int countMonthlyAccruals(LocalDate joiningDate, LocalDate asOfDate) {
        LocalDate cursor = LocalDate.of(asOfDate.getYear(), 1, 1);
        int accruals = 0;

        while (!cursor.isAfter(asOfDate)) {
            if (!cursor.isBefore(joiningDate)) {
                accruals++;
            }
            cursor = cursor.plusMonths(1);
        }

        return accruals;
    }

    private LocalDate resolveLastAccrualOn(LeavePolicyEntity policy, LocalDate joiningDate, LocalDate asOfDate) {
        if (joiningDate.isAfter(asOfDate) || policy.getAccrualRate() == null || policy.getAccrualRate() <= 0) {
            return null;
        }

        if (policy.getAccrualType() == AccrualType.YEARLY) {
            return resolveYearlyAccrualDate(joiningDate, asOfDate);
        }

        LocalDate cursor = LocalDate.of(asOfDate.getYear(), 1, 1);
        LocalDate lastAccrual = null;
        while (!cursor.isAfter(asOfDate)) {
            if (!cursor.isBefore(joiningDate)) {
                lastAccrual = cursor;
            }
            cursor = cursor.plusMonths(1);
        }
        return lastAccrual;
    }

    private LocalDate resolveYearlyAccrualDate(LocalDate joiningDate, LocalDate asOfDate) {
        LocalDate startOfYear = LocalDate.of(asOfDate.getYear(), 1, 1);
        if (joiningDate.getYear() == asOfDate.getYear() && joiningDate.isAfter(startOfYear)) {
            return joiningDate;
        }
        return startOfYear;
    }

    private LocalDate resolveJoiningDate(UserEntity user) {
        return user.getJoiningDate() != null ? user.getJoiningDate() : LocalDate.now();
    }

    private void saveBalances(List<LeaveBalanceEntity> balances) {
        if (balances.isEmpty()) {
            return;
        }

        try {
            leaveBalanceRepository.saveAll(balances);
        } catch (DataIntegrityViolationException ignored) {
            balances.forEach(balance -> {
                try {
                    leaveBalanceRepository.save(balance);
                } catch (DataIntegrityViolationException exception) {
                    log.debug("Skipping concurrent leave balance update for user {} and leave type {}",
                            balance.getUserId(), balance.getLeaveTypeId());
                }
            });
        }
    }

    private void saveBalanceWithOpeningLedger(LeaveBalanceEntity balance, UUID tenantId, String referenceId) {
        try {
            leaveBalanceRepository.save(balance);
            leaveLedgerWriteService.recordOpeningBalance(balance, tenantId, referenceId);
        } catch (DataIntegrityViolationException ignored) {
            log.debug("Skipping concurrent leave balance initialization for user {} and leave type {}",
                    balance.getUserId(), balance.getLeaveTypeId());
        }
    }

    private UUID requireTenant(AuthenticatedUser actor) {
        if (actor.tenantId() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Operation is only allowed for tenant users");
        }
        return actor.tenantId();
    }

    private UUID requireTenantAdmin(AuthenticatedUser actor) {
        UUID tenantId = requireTenant(actor);
        if (actor.role() != Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only ADMIN can manage leave policies");
        }
        return tenantId;
    }

    private void restoreTenantContext(String previousTenant) {
        if (previousTenant != null && !previousTenant.isBlank()) {
            TenantContext.setCurrentTenant(previousTenant);
            return;
        }

        TenantContext.clear();
    }

    private LeavePolicyResponse toResponse(LeavePolicyEntity policy, String leaveTypeName) {
        return LeavePolicyResponse.builder()
                .id(policy.getId())
                .tenantId(policy.getTenantId())
                .leaveTypeId(policy.getLeaveTypeId())
                .leaveTypeName(leaveTypeName)
                .accrualType(policy.getAccrualType())
                .accrualRate(policy.getAccrualRate())
                .maxCarryForward(policy.getMaxCarryForward())
                .allowNegative(policy.isAllowNegative())
                .probationMonths(policy.getProbationMonths())
                .createdAt(policy.getCreatedAt())
                .updatedAt(policy.getUpdatedAt())
                .build();
    }
}
