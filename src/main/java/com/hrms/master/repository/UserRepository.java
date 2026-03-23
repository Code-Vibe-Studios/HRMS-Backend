package com.hrms.master.repository;

import com.hrms.master.entity.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<UserEntity, String> {

    Optional<UserEntity> findByEmailAndTenantId(String email, UUID tenantId);

    Optional<UserEntity> findByEmailAndTenantIdIsNull(String email);

    List<UserEntity> findAllByTenantId(UUID tenantId);

    Optional<UserEntity> findByIdAndTenantId(String id, UUID tenantId);

    boolean existsByEmailAndTenantId(String email, UUID tenantId);
}
