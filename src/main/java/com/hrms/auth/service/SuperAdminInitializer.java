package com.hrms.auth.service;

import com.hrms.common.enums.Role;
import com.hrms.master.entity.UserEntity;
import com.hrms.master.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Slf4j
@Component
@RequiredArgsConstructor
public class SuperAdminInitializer implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.super-admin.email:admin@hrms.com}")
    private String superAdminEmail;

    @Value("${app.super-admin.password:admin123}")
    private String superAdminRawPassword;

    @Transactional(transactionManager = "masterTransactionManager")
    @Override
    public void run(ApplicationArguments args) {
        userRepository.findAnyByEmailAndTenantIdIsNull(superAdminEmail)
                .ifPresentOrElse(
                        existing -> log.info("SUPER_ADMIN already present: {}", existing.getEmail()),
                        () -> {
                            UserEntity superAdmin = UserEntity.builder()
                                    .id("SUPER_ADMIN")
                                    .email(superAdminEmail)
                                    .fullName("Super Admin")
                                    .password(passwordEncoder.encode(superAdminRawPassword))
                                    .tenantId(null)
                                    .role(Role.SUPER_ADMIN)
                                    .designation("System Administrator")
                                    .joiningDate(LocalDate.now())
                                    .isFirstLogin(false)
                                    .build();
                            userRepository.save(superAdmin);
                            log.info("SUPER_ADMIN initialized at startup");
                        }
                );
    }
}
