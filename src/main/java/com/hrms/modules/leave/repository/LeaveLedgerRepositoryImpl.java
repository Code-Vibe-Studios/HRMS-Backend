package com.hrms.modules.leave.repository;

import com.hrms.common.enums.LeaveLedgerReason;
import com.hrms.common.enums.Role;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class LeaveLedgerRepositoryImpl implements LeaveLedgerQueryRepository {

    private static final String CANONICAL_COLLATION = "utf8mb4_unicode_ci";

    @PersistenceContext(unitName = "tenant")
    private EntityManager entityManager;

    @Value("${app.multitenancy.master-catalog}")
    private String masterCatalog;

    @Override
    public Page<LeaveLedgerQueryRow> searchLedger(LeaveLedgerQueryCriteria criteria, Pageable pageable) {
        String usersTable = "`" + validateCatalog(masterCatalog) + "`.users";

        StringBuilder whereClause = new StringBuilder("""
                where ll.tenant_id = :tenantId
                """);

        if (criteria.startInclusive() != null && criteria.endExclusive() != null) {
            whereClause.append("""
                    
                      and ll.created_at >= :startInclusive
                      and ll.created_at < :endExclusive
                    """);
        }

        appendRoleScope(whereClause, criteria.actorRole());

        if (criteria.requestedUserId() != null && !criteria.requestedUserId().isBlank()) {
            whereClause.append("""
                    
                      and ll.user_id = :requestedUserId
                    """);
        }

        if (criteria.search() != null && !criteria.search().isBlank()) {
            whereClause.append("""
                    
                      and (
                            u.full_name like :search
                            or u.email like :search
                      )
                    """);
        }

        String fromClause = """
                from leave_ledger ll
                join leave_types lt on lt.id = ll.leave_type_id
                join %s u
                  on %s = %s
                 and %s = %s
                 and u.is_deleted = false
                """.formatted(
                usersTable,
                collated("u.id"),
                collated("ll.user_id"),
                collated("u.tenant_id"),
                collated("ll.tenant_id")
        );

        String selectSql = """
                select ll.user_id,
                       ll.change_amount,
                       ll.reason,
                       ll.reference_id,
                       ll.created_at,
                       lt.name,
                       u.full_name
                """ + fromClause + whereClause + """
                
                order by ll.created_at desc, ll.id desc
                """;

        String countSql = "select count(*) " + fromClause + whereClause;

        Query query = entityManager.createNativeQuery(selectSql);
        Query countQuery = entityManager.createNativeQuery(countSql);
        bindParameters(query, criteria);
        bindParameters(countQuery, criteria);

        query.setFirstResult((int) pageable.getOffset());
        query.setMaxResults(pageable.getPageSize());

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<LeaveLedgerQueryRow> content = rows.stream()
                .map(this::mapRow)
                .toList();

        long total = ((Number) countQuery.getSingleResult()).longValue();
        return new PageImpl<>(content, pageable, total);
    }

    private void appendRoleScope(StringBuilder whereClause, Role actorRole) {
        if (actorRole == Role.EMPLOYEE) {
            whereClause.append("""
                    
                      and ll.user_id = :actorUserId
                    """);
        }
    }

    private void bindParameters(Query query, LeaveLedgerQueryCriteria criteria) {
        query.setParameter("tenantId", criteria.tenantId().toString());

        if (criteria.actorRole() == Role.EMPLOYEE) {
            query.setParameter("actorUserId", criteria.actorUserId());
        }

        if (criteria.startInclusive() != null && criteria.endExclusive() != null) {
            query.setParameter("startInclusive", Timestamp.from(criteria.startInclusive()));
            query.setParameter("endExclusive", Timestamp.from(criteria.endExclusive()));
        }

        if (criteria.requestedUserId() != null && !criteria.requestedUserId().isBlank()) {
            query.setParameter("requestedUserId", criteria.requestedUserId());
        }

        if (criteria.search() != null && !criteria.search().isBlank()) {
            query.setParameter("search", criteria.search());
        }
    }

    private LeaveLedgerQueryRow mapRow(Object[] row) {
        return new LeaveLedgerQueryRow(
                (String) row[0],
                toBigDecimal(row[1]),
                LeaveLedgerReason.valueOf((String) row[2]),
                (String) row[3],
                toInstant(row[4]),
                (String) row[5],
                (String) row[6]
        );
    }

    private BigDecimal toBigDecimal(Object value) {
        if (value instanceof BigDecimal bigDecimal) {
            return bigDecimal;
        }
        if (value instanceof Number number) {
            return BigDecimal.valueOf(number.doubleValue());
        }
        return null;
    }

    private Instant toInstant(Object value) {
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant();
        }
        if (value instanceof Instant instant) {
            return instant;
        }
        return null;
    }

    private String validateCatalog(String catalog) {
        if (catalog == null || !catalog.matches("^[A-Za-z0-9_]+$")) {
            throw new IllegalStateException("Invalid master catalog configuration");
        }
        return catalog;
    }

    private String collated(String expression) {
        return "CONVERT(" + expression + " USING utf8mb4) COLLATE " + CANONICAL_COLLATION;
    }
}
