# HRMS Backend (Multi-Tenant Spring Boot)

Spring Boot 3 backend for a multi-tenant HRMS SaaS using MySQL database-per-tenant architecture.

## Stack

- Java 17
- Spring Boot 3
- Spring Security (JWT)
- Spring Data JPA (Hibernate)
- MySQL
- Flyway
- Lombok

## Multi-Tenant Architecture

- Master DB: `defaultdb`
  - `tenants`
  - `users`
  - `tenant_sequences`
- Tenant DB per customer: `tenant_<uuid>`
  - `leave_requests`
  - `attendance`
  - `leave_types`
  - `leave_balance`

Hibernate multi-tenancy strategy is `DATABASE`, and switching is done using `connection.setCatalog(...)`.

## Identity and Access Updates

- Login now uses `tenantCode` instead of tenant UUID for tenant users.
- `tenants.tenant_code` added (`UNIQUE`, uppercase alphanumeric by validation).
- User IDs are business IDs generated as `<TENANT_CODE>-NNNN` (example `ACME-0007`).
- `users.is_first_login` added:
  - New users: `true`
  - After password change: `false`
- JWT/login response now includes `isFirstLogin`.
- User update is `ADMIN` only.
- New self-service endpoint: `PUT /profile/password`.
- Added `users.joining_date` for leave proration.

## Phase 2 Modules

- Attendance:
  - `POST /attendance/clock-in`
  - `POST /attendance/clock-out`
  - `GET /attendance/me`
  - `GET /attendance` (HR/ADMIN with filters)
- Leave policy and balance:
  - `GET /leave-types`
  - `POST /leave-types` (ADMIN)
  - `GET /leave-balance/me`
  - `PUT /leave-balance/{userId}` (HR override)
- Dashboard:
  - `GET /dashboard` (ADMIN/HR/EMPLOYEE role-specific payload)
- Super admin analytics:
  - `GET /super-admin/tenants`
  - `GET /super-admin/stats`
  - `GET /super-admin/tenants/{tenantId}/users`

## Core Auth Flow

1. `POST /auth/login` with `email`, `password`, `tenantCode` (tenant users).
2. Backend resolves tenant by `tenantCode`, then authenticates via `email + tenantId`.
3. JWT includes: `userId`, `role`, `tenantId`, `databaseName`, `isFirstLogin`.
4. Filters resolve tenant DB name from JWT and set `TenantContext`.
5. Hibernate routes tenant queries to the correct database.

## Setup

1. Ensure master DB exists:

```sql
CREATE DATABASE defaultdb CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

2. Configure DB/app properties in `/src/main/resources/application.yml`.
3. Run app:

```bash
mvn spring-boot:run
```

For local auto-restart on code/resource changes, use the local profile:

```bash
SPRING_PROFILES_ACTIVE=local mvn spring-boot:run
```

Notes:
- This is local-only. Base config keeps DevTools restart disabled.
- Resource changes restart immediately.
- Java code changes require recompilation by your IDE/build tool before restart picks them up.

At startup, SUPER_ADMIN is auto-created if not present.

## API Groups

- Auth: `/auth/**`
- Tenant onboarding: `/tenants/**` (SUPER_ADMIN)
- User management: `/users/**`
- Profile self-service: `/profile/**`
- Leave module: `/leaves/**`
- Leave policy: `/leave-types/**`, `/leave-balance/**`
- Attendance module: `/attendance/**`
- Dashboard: `/dashboard`
- Super admin analytics: `/super-admin/**`

Detailed endpoint contracts are in `/API_ENDPOINTS.md`.

## Notes

- Users and employees are the same table (`users`).
- Tenant-scoped data isolation is via DB switching, not tenant ID filtering in tenant tables.
- `TenantContext` is always cleared per request.
