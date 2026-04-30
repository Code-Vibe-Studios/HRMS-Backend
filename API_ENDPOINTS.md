# HRMS API Endpoint Reference

This document describes the current endpoint contracts in the codebase (Phase 1 + Phase 2).

## Global Rules

- Base URL: `http://localhost:8080` (or configured server port)
- Authentication: `Bearer <JWT>` for all endpoints except `POST /auth/login`
- Content type: `application/json`

## Tenant Enforcement

- Tenant context not required: `/auth/**`, `/tenants/**`, `/profile/**`, `/super-admin/**`
- Tenant context required: all other endpoints
- `SUPER_ADMIN` can access only `/auth/**`, `/tenants/**`, `/profile/**`, `/super-admin/**`
- Tenant users can authenticate and call secured APIs only while their tenant status is `ACTIVE`.

## Common Error Format

```json
{
  "timestamp": "2026-03-23T12:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation message",
  "path": "/users"
}
```

## 1) Authentication

### `POST /auth/login`

Also available under `/api/auth/login`.

Request:
```json
{
  "email": "owner@acme.com",
  "password": "Owner@123!",
  "tenantCode": "ACME"
}
```

Notes:
- `tenantCode` is required for tenant users.
- `SUPER_ADMIN` can login without `tenantCode`.

Success (200):
```json
{
  "token": "<JWT>",
  "userId": "ACME-0001",
  "email": "owner@acme.com",
  "role": "ADMIN",
  "tenantId": "5bc319cb-fc3d-4bd8-b790-2d717f9425dc",
  "tenantCode": "ACME",
  "databaseName": "tenant_5bc319cb-fc3d-4bd8-b790-2d717f9425dc",
  "tenantLogoUrl": "/uploads/tenant-logos/5bc319cb-fc3d-4bd8-b790-2d717f9425dc-logo.png",
  "logoUrl": "/uploads/tenant-logos/5bc319cb-fc3d-4bd8-b790-2d717f9425dc-logo.png",
  "companyLogoUrl": "/uploads/tenant-logos/5bc319cb-fc3d-4bd8-b790-2d717f9425dc-logo.png",
  "isFirstLogin": true,
  "mustChangePassword": false
}
```

### `POST /auth/reset-password` (Any authenticated role)

Request:
```json
{
  "newPassword": "New@123!"
}
```

Notes:
- Requires valid JWT.
- Clears `mustChangePassword` after successful reset.

## 2) Tenant Onboarding

### `POST /tenants` (SUPER_ADMIN)

Also available under `/api/tenants`.
Supports both `application/json` and `multipart/form-data`.

JSON request:
```json
{
  "name": "Acme Corp",
  "tenantCode": "ACME",
  "adminEmail": "owner@acme.com",
  "adminPassword": "Owner@123!",
  "adminDesignation": "Tenant Owner"
}
```

Multipart fields:
- `name`
- `tenantCode`
- `adminEmail`
- `adminPassword`
- `adminDesignation`
- `logo` optional file

Logo rules:
- Allowed types: `image/png`, `image/jpeg`, `image/webp`, `image/svg+xml`
- Max size: 2MB
- Logo URLs are relative by default, e.g. `/uploads/tenant-logos/example.png`.
- Set `APP_PUBLIC_BASE_URL=https://api.hrms.codevibestudios.com` to return absolute logo URLs.

Success (201):
```json
{
  "id": "5bc319cb-fc3d-4bd8-b790-2d717f9425dc",
  "name": "Acme Corp",
  "tenantCode": "ACME",
  "databaseName": "tenant_5bc319cb-fc3d-4bd8-b790-2d717f9425dc",
  "status": "ACTIVE",
  "tenantLogoUrl": "/uploads/tenant-logos/5bc319cb-fc3d-4bd8-b790-2d717f9425dc-logo.png",
  "logoUrl": "/uploads/tenant-logos/5bc319cb-fc3d-4bd8-b790-2d717f9425dc-logo.png",
  "companyLogoUrl": "/uploads/tenant-logos/5bc319cb-fc3d-4bd8-b790-2d717f9425dc-logo.png",
  "createdAt": "2026-03-23T12:00:00Z",
  "updatedAt": "2026-03-23T12:00:00Z",
  "deactivatedAt": null,
  "deletedAt": null,
  "adminUserId": "ACME-0001",
  "adminEmail": "owner@acme.com"
}
```

### Tenant lifecycle (SUPER_ADMIN)

- `PATCH /super-admin/tenants/{tenantId}/deactivate`
- `PATCH /api/super-admin/tenants/{tenantId}/deactivate`
- `PATCH /super-admin/tenants/{tenantId}/activate`
- `PATCH /api/super-admin/tenants/{tenantId}/activate`
- `DELETE /super-admin/tenants/{tenantId}`
- `DELETE /api/super-admin/tenants/{tenantId}`
- `PATCH /super-admin/tenants/{tenantId}/logo`
- `PATCH /api/super-admin/tenants/{tenantId}/logo`

Notes:
- Deactivate sets tenant status to `INACTIVE` and records `deactivatedAt`.
- Activate sets tenant status to `ACTIVE`.
- Delete is a soft delete only: it sets status to `DELETED` and records `deletedAt`.
- Logo update accepts `multipart/form-data` with required `logo` file and uses the same logo validation rules as onboarding.

## 3) User Management

### `POST /users` (ADMIN, HR)

Request:
```json
{
  "email": "emp1@acme.com",
  "password": "Emp@123!",
  "role": "EMPLOYEE",
  "joiningDate": "2026-03-01",
  "designation": "Software Engineer"
}
```

Rules:
- ADMIN can create `HR`, `EMPLOYEE`
- HR can create `EMPLOYEE`
- User ID is generated (`<TENANT_CODE>-NNNN`)
- `joiningDate` defaults to current date if omitted

### `GET /users` (ADMIN, HR)

### `GET /users/hr` (ADMIN, HR, EMPLOYEE)

Response:
```json
[
  {
    "id": "ACME-0002",
    "name": "HR Manager",
    "email": "hr@acme.com"
  }
]
```

### `PUT /users/{id}` (ADMIN only)

### `PUT /users/{id}/expire-password` (ADMIN only)

Behavior:
- Sets temporary password to `password` (BCrypt hashed in DB).
- Sets `mustChangePassword = true`.

## 4) Profile Management

### `PUT /profile/password` (Any authenticated role)

Request:
```json
{
  "oldPassword": "Old@123!",
  "newPassword": "New@123!"
}
```

## 5) Leave Requests

### `POST /leaves` (EMPLOYEE, HR)

Request:
```json
{
  "fromDate": "2026-04-10",
  "toDate": "2026-04-12",
  "leaveTypeId": "f2d75ef3-3bb1-4ad0-a427-1f81cbf12086",
  "assignedToUserId": "ACME-0002"
}
```

Notes:
- `leaveTypeId` is mandatory.
- Balance is validated at apply time and revalidated on approval.

### `GET /leaves` (EMPLOYEE, HR, ADMIN)

### `PUT /leaves/{id}/status` (HR, ADMIN)

Rules:
- Only assigned leader can approve/reject
- HR approves EMPLOYEE leaves
- ADMIN approves HR leaves

## 6) Leave Policy & Balance

### `GET /leave-types` (ADMIN, HR, EMPLOYEE)

Notes:
- ADMIN gets all leave types (active + inactive).
- HR and EMPLOYEE get only active leave types.

### `POST /leave-types` (ADMIN)

Request:
```json
{
  "name": "ANNUAL",
  "annualLimit": 24,
  "isActive": true
}
```

### `PUT /leave-types/{id}` (ADMIN)

Request (partial update supported):
```json
{
  "name": "SICK",
  "annualLimit": 12,
  "isActive": false
}
```

### `GET /leave-balance/me` (HR, EMPLOYEE)

Returns leave balances for all tenant leave types. If a balance row is missing for a leave type, the API still returns that leave type with `0` values instead of skipping it.

Response:
```json
[
  {
    "leaveTypeId": "f2d75ef3-3bb1-4ad0-a427-1f81cbf12086",
    "leaveTypeName": "CASUAL",
    "total": 12,
    "used": 2,
    "remaining": 10
  },
  {
    "leaveTypeId": "1a799810-f668-4fb9-8a25-f267f1fc16d7",
    "leaveTypeName": "SICK",
    "total": 12,
    "used": 0,
    "remaining": 12
  }
]
```

### `PUT /leave-balance/{userId}` (HR)

Request:
```json
{
  "leaveTypeId": "f2d75ef3-3bb1-4ad0-a427-1f81cbf12086",
  "total": 20,
  "used": 5
}
```

### `POST /admin/recalculate-leave-balances` (ADMIN)

Rebuilds leave balances for all users in the current tenant using the latest leave types and proration logic.

Request:
```http
POST /admin/recalculate-leave-balances
Authorization: Bearer <jwt>
```

Response:
```json
{
  "message": "Leave balances recalculated successfully"
}
```

## 7) Attendance

### `POST /attendance/clock-in` (EMPLOYEE, HR)

### `POST /attendance/clock-out` (EMPLOYEE, HR)

### `GET /attendance/me` (EMPLOYEE, HR, ADMIN)

Optional query:
- `fromDate=YYYY-MM-DD`
- `toDate=YYYY-MM-DD`

### `GET /attendance/me/today` (EMPLOYEE, HR, ADMIN)

Response:
```json
{
  "id": "c5b4dd89-6f5f-4f1c-a6e9-bc4f5e2b6c8a",
  "userId": "ACME-0007",
  "date": "2026-03-23",
  "clockInTime": "2026-03-23T09:15:00",
  "clockOutTime": null,
  "workedHours": 0.00,
  "status": "HALF_DAY"
}
```

### `GET /attendance/report` (EMPLOYEE, HR, ADMIN)

Role behavior:
- EMPLOYEE: always gets own report, even if `userId` is provided.
- HR: can get own report, a specific tenant user's report, or a tenant-wide aggregate.
- ADMIN: can get a specific tenant user's report, or a tenant-wide aggregate.

Query params:
- `fromDate=YYYY-MM-DD` (required)
- `toDate=YYYY-MM-DD` (required)
- `userId=ACME-0007` (optional)

Notes:
- `fromDate` must be on or before `toDate`.
- Maximum allowed range is 1 year.
- Aggregation prefers explicit rows in the `attendance` table.
- For months fully covered by the requested range, if a user-month has no raw `attendance` rows but has imported `attendance_summary` data, the API falls back to `attendance_summary`.
- For partial-month ranges, fallback is not applied because monthly summary data cannot be split safely into day-level partial totals.
- One attendance row is allowed per user per day via the `uq_attendance_user_date` constraint.
- Missing days are not synthesized into `ABSENT` rows because the system does not currently store daily absences or maintain a working-day calendar.
- In the current schema, `absent` is `0` unless explicit `ABSENT` rows are introduced later.

Sample requests:
```http
GET /attendance/report?fromDate=2026-03-01&toDate=2026-03-31
Authorization: Bearer <jwt>
```

```http
GET /attendance/report?fromDate=2026-03-01&toDate=2026-03-31&userId=ACME-0007
Authorization: Bearer <jwt>
```

Response:
```json
{
  "fromDate": "2026-03-01",
  "toDate": "2026-03-31",
  "present": 12,
  "absent": 0,
  "halfDay": 3,
  "total": 15,
  "effectivePresent": 13.5,
  "userFullName": "Employee Name"
}
```

### `POST /attendance/export` (EMPLOYEE, HR, ADMIN)

Request:
```json
{
  "fromDate": "2026-03-01",
  "toDate": "2026-03-31",
  "userId": "ACME-0007"
}
```

Notes:
- `userId` is optional.
- Returns an `.xlsx` file.
- Sheet 1: `Daywise`
- Sheet 2: `Monthwise`
- Workbook generation uses Apache POI `SXSSFWorkbook` for streaming writes.
- `Monthwise` export uses the same fallback behavior as the report API for fully covered months with imported `attendance_summary` rows.
- `Daywise` export uses only raw `attendance` rows.
- If summary fallback is used, the `Daywise` sheet includes one informational row explaining that daywise attendance is not available for bulk-uploaded monthly summary data.
- Missing days are not generated as absent rows.
- Response headers:
  - `Content-Type: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`
  - `Content-Disposition: attachment; filename=attendance-report.xlsx`
- `Daywise` columns:
  - `Date`
  - `Employee Name`
  - `Email`
  - `Present`
  - `Absent`
  - `Half Day`
  - `Total`
- `Monthwise` columns:
  - `Employee Name`
  - `Email`
  - `Month`
  - `Present`
  - `Absent`
  - `Half Day`
  - `Total`

### `GET /attendance/me/monthly` (EMPLOYEE, HR)

Legacy compatibility endpoint for older clients.

Behavior:
- returns the logged-in user's current-month attendance report
- internally uses the date-range report logic with:
  - `fromDate = first day of current month`
  - `toDate = last day of current month`
- supports the same monthly-summary fallback as `GET /attendance/report` when the current month is fully covered
- same response shape as `GET /attendance/report`

### `GET /attendance` (HR, ADMIN)

Optional query:
- `date=YYYY-MM-DD`
- `userId=ACME-0007`

Notes:
- For `HR`, team attendance is restricted to current date only.
- For `ADMIN`, existing date-based filters remain available.

## 8) Dashboard

### `GET /dashboard` (ADMIN, HR, EMPLOYEE)

Role-specific response:
- ADMIN: `totalEmployees`, `todayAttendanceCount`, `pendingLeaves`
- HR: `teamAttendance`, `pendingApprovals`
- EMPLOYEE: `leaveBalanceSummary`, `recentAttendance`

## 9) Super Admin Analytics

### `GET /super-admin/tenants` (SUPER_ADMIN)

Returns per-tenant:
- `tenantId`, `tenantName`, `tenantCode`, `status`, `tenantLogoUrl`, `logoUrl`, `companyLogoUrl`
- `totalUsers`, `adminCount`, `hrCount`, `employeeCount`

### `GET /super-admin/stats` (SUPER_ADMIN)

Returns:
- `totalTenants`, `totalUsers`, `avgUsersPerTenant`

### `GET /super-admin/tenants/{tenantId}/users?page=0&size=10&search=abc&role=ADMIN&status=ACTIVE` (SUPER_ADMIN)

Also available under `/api/super-admin/tenants/{tenantId}/users`.
Omit `status` to include both active and inactive users.

Returns:
```json
{
  "content": [
    {
      "id": "ACME-0001",
      "name": "John Doe",
      "email": "john@example.com",
      "role": "EMPLOYEE",
      "status": "ACTIVE",
      "employeeId": "ACME-0001"
    }
  ],
  "totalElements": 100,
  "totalPages": 10,
  "currentPage": 0,
  "size": 10
}
```

### `GET /super-admin/tenants/{tenantId}/users/{userId}` (SUPER_ADMIN)

Also available under `/api/super-admin/tenants/{tenantId}/users/{userId}`.

Rules:
- Validates that `userId` belongs to `tenantId`.
- Does not require tenant context on the SUPER_ADMIN JWT.

Response:
```json
{
  "id": "ACME-0001",
  "employeeId": "ACME-0001",
  "name": "John Doe",
  "fullName": "John Doe",
  "email": "john@example.com",
  "role": "EMPLOYEE",
  "status": "ACTIVE",
  "tenantId": "5bc319cb-fc3d-4bd8-b790-2d717f9425dc",
  "designation": "Software Engineer",
  "joiningDate": "2026-03-01",
  "isFirstLogin": false,
  "createdAt": "2026-03-23T12:00:00Z"
}
```

### `PATCH /super-admin/tenants/{tenantId}/users/{userId}/status` (SUPER_ADMIN)

Also available under `/api/super-admin/tenants/{tenantId}/users/{userId}/status`.

Request:
```json
{
  "status": "INACTIVE"
}
```

### `PATCH /super-admin/tenants/{tenantId}/users/{userId}/reset-password` (SUPER_ADMIN)

Also available under `/api/super-admin/tenants/{tenantId}/users/{userId}/reset-password`.

Use this after reactivating a deleted user when they no longer know their old password.

Rules:
- Validates that `userId` belongs to `tenantId`.
- Generates a temporary password.
- Sets `mustChangePassword = true` and enforces password change on next login.

Response:
```json
{
  "message": "Temporary password generated successfully",
  "temporaryPassword": "N4@Example!",
  "user": {
    "id": "CSHR-0007",
    "name": "Mounish",
    "email": "mounish@gmail.com",
    "role": "EMPLOYEE",
    "status": "ACTIVE",
    "employeeId": "CSHR-0007",
    "fullName": "Mounish",
    "tenantId": "a2dcf6be-9237-43c8-b7e9-80db5c1c40d5",
    "designation": "Software Engineer",
    "joiningDate": "2026-03-01",
    "isFirstLogin": true,
    "createdAt": "2026-03-23T12:00:00Z"
  }
}
```

Rules:
- `status` must be `ACTIVE` or `INACTIVE`.
- Validates that `userId` belongs to `tenantId`.
- Does not physically delete users; `INACTIVE` maps to soft-delete state.

Response:
```json
{
  "id": "ACME-0001",
  "name": "John Doe",
  "email": "john@example.com",
  "role": "EMPLOYEE",
  "status": "INACTIVE",
  "employeeId": "ACME-0001",
  "fullName": "John Doe",
  "tenantId": "5bc319cb-fc3d-4bd8-b790-2d717f9425dc",
  "designation": "Software Engineer",
  "joiningDate": "2026-03-01",
  "isFirstLogin": false,
  "createdAt": "2026-03-23T12:00:00Z"
}
```
