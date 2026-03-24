package com.hrms.master.repository;

import com.hrms.common.enums.Role;
import com.hrms.master.entity.UserEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<UserEntity, String> {

    Optional<UserEntity> findByEmailAndTenantId(String email, UUID tenantId);

    Optional<UserEntity> findByEmailAndTenantIdIsNull(String email);

    List<UserEntity> findAllByTenantId(UUID tenantId);

    Optional<UserEntity> findByIdAndTenantId(String id, UUID tenantId);

    boolean existsByEmailAndTenantId(String email, UUID tenantId);

    List<UserEntity> findAllByTenantIdAndRole(UUID tenantId, Role role);

    List<UserEntity> findAllByTenantIdAndRoleOrderByEmailAsc(UUID tenantId, Role role);

    long countByTenantIdAndRole(UUID tenantId, Role role);

    long countByTenantIdAndRoleNot(UUID tenantId, Role role);

    long countByTenantIdAndRoleIn(UUID tenantId, Collection<Role> roles);

    long countByTenantIdIsNotNull();

    Page<UserEntity> findAllByTenantId(UUID tenantId, Pageable pageable);
}
