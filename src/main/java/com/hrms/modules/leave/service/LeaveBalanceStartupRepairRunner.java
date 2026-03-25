package com.hrms.modules.leave.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.leave-balances.fix-on-startup", havingValue = "true")
public class LeaveBalanceStartupRepairRunner implements ApplicationRunner {

    private final LeaveBalanceAdminService leaveBalanceAdminService;

    @Override
    public void run(ApplicationArguments args) {
        LeaveBalanceRepairResult result = leaveBalanceAdminService.fixLeaveBalancesForAllUsers();
        log.info(
                "Leave balance startup repair completed. Created: {}, Updated: {}",
                result.createdCount(),
                result.updatedCount()
        );
    }
}
