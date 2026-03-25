package com.hrms.modules.leave.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class LeavePolicyScheduler {

    private final LeavePolicyService leavePolicyService;

    @Scheduled(cron = "${app.leave-policy.carry-forward-cron:0 5 0 1 1 *}", zone = "${app.leave-policy.scheduler-zone:UTC}")
    public void runYearStartCarryForward() {
        log.info("Starting leave policy carry-forward job");
        leavePolicyService.applyCarryForward();
        log.info("Completed leave policy carry-forward job");
    }

    @Scheduled(cron = "${app.leave-policy.monthly-accrual-cron:0 15 0 1 * *}", zone = "${app.leave-policy.scheduler-zone:UTC}")
    public void runMonthlyAccrual() {
        log.info("Starting leave policy monthly accrual job");
        leavePolicyService.applyAccrual();
        log.info("Completed leave policy monthly accrual job");
    }
}
