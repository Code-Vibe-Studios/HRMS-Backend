package com.hrms.master.repository;

import com.hrms.common.enums.Role;
import com.hrms.master.entity.UserEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<UserEntity, String> {

    @Query("""
            select u from UserEntity u
            where u.email = :email
              and u.tenantId = :tenantId
              and u.isDeleted = false
            """)
    Optional<UserEntity> findByEmailAndTenantId(@Param("email") String email, @Param("tenantId") UUID tenantId);

    @Query("""
            select u from UserEntity u
            where u.email = :email
              and u.tenantId is null
              and u.isDeleted = false
            """)
    Optional<UserEntity> findByEmailAndTenantIdIsNull(@Param("email") String email);

    @Query("""
            select u from UserEntity u
            where u.email = :email
              and u.tenantId is null
            """)
    Optional<UserEntity> findAnyByEmailAndTenantIdIsNull(@Param("email") String email);

    @Query("""
            select u from UserEntity u
            where u.tenantId = :tenantId
              and u.isDeleted = false
            """)
    List<UserEntity> findAllByTenantId(@Param("tenantId") UUID tenantId);

    @Query("""
            select u from UserEntity u
            where u.id = :id
              and u.tenantId = :tenantId
              and u.isDeleted = false
            """)
    Optional<UserEntity> findByIdAndTenantId(@Param("id") String id, @Param("tenantId") UUID tenantId);

    @Query("""
            select u from UserEntity u
            where u.id = :id
              and u.tenantId = :tenantId
            """)
    Optional<UserEntity> findAnyByIdAndTenantId(@Param("id") String id, @Param("tenantId") UUID tenantId);

    @Query("""
            select u from UserEntity u
            where u.id = :id
              and u.isDeleted = false
            """)
    Optional<UserEntity> findActiveById(@Param("id") String id);

    boolean existsByEmailAndTenantId(String email, UUID tenantId);

    @Query("""
            select u from UserEntity u
            where u.tenantId = :tenantId
              and u.role = :role
              and u.isDeleted = false
            """)
    List<UserEntity> findAllByTenantIdAndRole(@Param("tenantId") UUID tenantId, @Param("role") Role role);

    @Query("""
            select u from UserEntity u
            where u.tenantId = :tenantId
              and u.role in :roles
              and u.isDeleted = false
            order by u.email asc
            """)
    List<UserEntity> findAllByTenantIdAndRoleIn(
            @Param("tenantId") UUID tenantId,
            @Param("roles") Collection<Role> roles
    );

    @Query("""
            select u from UserEntity u
            where u.tenantId = :tenantId
              and u.role = :role
              and u.isDeleted = false
            order by u.email asc
            """)
    List<UserEntity> findAllByTenantIdAndRoleOrderByEmailAsc(
            @Param("tenantId") UUID tenantId,
            @Param("role") Role role
    );

    @Query("""
            select count(u) from UserEntity u
            where u.tenantId = :tenantId
              and u.role = :role
              and u.isDeleted = false
            """)
    long countByTenantIdAndRole(@Param("tenantId") UUID tenantId, @Param("role") Role role);

    @Query("""
            select count(u) from UserEntity u
            where u.tenantId = :tenantId
              and u.role <> :role
              and u.isDeleted = false
            """)
    long countByTenantIdAndRoleNot(@Param("tenantId") UUID tenantId, @Param("role") Role role);

    @Query("""
            select count(u) from UserEntity u
            where u.tenantId = :tenantId
              and u.role in :roles
              and u.isDeleted = false
            """)
    long countByTenantIdAndRoleIn(@Param("tenantId") UUID tenantId, @Param("roles") Collection<Role> roles);

    @Query("""
            select count(u) from UserEntity u
            where u.tenantId is not null
              and u.isDeleted = false
            """)
    long countByTenantIdIsNotNull();

    boolean existsByIdAndIsDeletedFalse(String id);

    @Query(
            value = """
                    select u from UserEntity u
                    where u.tenantId = :tenantId
                      and u.isDeleted = false
                    """,
            countQuery = """
                    select count(u) from UserEntity u
                    where u.tenantId = :tenantId
                      and u.isDeleted = false
                    """
    )
    Page<UserEntity> findAllByTenantId(@Param("tenantId") UUID tenantId, Pageable pageable);

    @Query(
            value = """
                    select u from UserEntity u
                    where u.tenantId = :tenantId
                      and (:role is null or u.role = :role)
                      and (:deleted is null or u.isDeleted = :deleted)
                      and (
                            :search is null
                            or lower(u.fullName) like :search
                            or lower(u.email) like :search
                            or lower(u.id) like :search
                      )
                    order by u.createdAt desc
                    """,
            countQuery = """
                    select count(u) from UserEntity u
                    where u.tenantId = :tenantId
                      and (:role is null or u.role = :role)
                      and (:deleted is null or u.isDeleted = :deleted)
                      and (
                            :search is null
                            or lower(u.fullName) like :search
                            or lower(u.email) like :search
                            or lower(u.id) like :search
                      )
                    """
    )
    Page<UserEntity> findTenantUsers(
            @Param("tenantId") UUID tenantId,
            @Param("search") String search,
            @Param("role") Role role,
            @Param("deleted") Boolean deleted,
            Pageable pageable
    );

    @Query("""
            select u from UserEntity u
            where u.tenantId = :tenantId
              and u.isDeleted = false
              and u.email in :emails
            """)
    List<UserEntity> findAllByTenantIdAndEmailIn(@Param("tenantId") UUID tenantId, @Param("emails") Collection<String> emails);

    @Query("""
            select u from UserEntity u
            where u.tenantId = :tenantId
              and u.isDeleted = false
              and u.id in :userIds
            """)
    List<UserEntity> findAllByTenantIdAndIdIn(@Param("tenantId") UUID tenantId, @Param("userIds") Collection<String> userIds);

    @Query("""
            select u from UserEntity u
            where u.tenantId = :tenantId
              and u.isDeleted = false
              and (
                    u.fullName like :query
                    or u.email like :query
              )
            order by u.fullName asc, u.email asc
            """)
    List<UserEntity> searchUsersForAdmin(
            @Param("tenantId") UUID tenantId,
            @Param("query") String query,
            Pageable pageable
    );

    default List<UserEntity> searchUsersForAdmin(UUID tenantId, String query, int limit) {
        return searchUsersForAdmin(tenantId, query, Pageable.ofSize(limit));
    }

    @Query("""
            select u from UserEntity u
            where u.tenantId = :tenantId
              and u.isDeleted = false
              and (
                    u.fullName like :query
                    or u.email like :query
              )
            order by u.fullName asc, u.email asc
            """)
    List<UserEntity> searchUsersForHr(
            @Param("tenantId") UUID tenantId,
            @Param("query") String query,
            Pageable pageable
    );

    default List<UserEntity> searchUsersForHr(UUID tenantId, String query, int limit) {
        return searchUsersForHr(tenantId, query, Pageable.ofSize(limit));
    }
}
