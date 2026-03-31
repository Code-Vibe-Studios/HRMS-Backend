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
  "databaseName": "tenant_5bc319cb-fc3d-4bd8-b790-2d717f9425dc",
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

Request:
```json
{
  "name": "Acme Corp",
  "tenantCode": "ACME",
  "adminEmail": "owner@acme.com",
  "adminPassword": "Owner@123!",
  "adminDesignation": "Tenant Owner"
}
```

Success (201):
```json
{
  "id": "5bc319cb-fc3d-4bd8-b790-2d717f9425dc",
  "name": "Acme Corp",
  "tenantCode": "ACME",
  "databaseName": "tenant_5bc319cb-fc3d-4bd8-b790-2d717f9425dc",
  "createdAt": "2026-03-23T12:00:00Z",
  "adminUserId": "ACME-0001",
  "adminEmail": "owner@acme.com"
}
```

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
- EMPLOYEE: always gets own monthly report, even if `userId` is provided.
- HR: can get own report, a specific tenant user's report, or a tenant-wide monthly aggregate.
- ADMIN: can get a specific tenant user's report, or a tenant-wide monthly aggregate.

Query params:
- `month=YYYY-MM` (required)
- `userId=ACME-0007` (optional)

Notes:
- The response prefers `attendance_summary` when imported monthly summary rows exist.
- If summary rows are missing, the API falls back to aggregating the raw `attendance` rows for that month.
- In raw-row fallback mode, `absent` remains `0` because absences are not stored in the `attendance` table.

Sample requests:
```http
GET /attendance/report?month=2026-03
Authorization: Bearer <jwt>
```

```http
GET /attendance/report?month=2026-03&userId=ACME-0007
Authorization: Bearer <jwt>
```

Response:
```json
{
  "month": "2026-03",
  "present": 12,
  "halfDay": 3,
  "absent": 0,
  "total": 15,
  "effectivePresent": 13.5,
  "userFullName": "Employee Name"
}
```

### `GET /attendance/me/monthly` (EMPLOYEE, HR)

Returns current-month attendance analytics for the logged-in user.

Sample request:
```http
GET /attendance/me/monthly
Authorization: Bearer <jwt>
```

Response:
```json
{
  "present": 12,
  "halfDay": 3,
  "absent": 2
}
```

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
- `tenantId`, `tenantName`, `tenantCode`
- `totalUsers`, `adminCount`, `hrCount`, `employeeCount`

### `GET /super-admin/stats` (SUPER_ADMIN)

Returns:
- `totalTenants`, `totalUsers`, `avgUsersPerTenant`

### `GET /super-admin/tenants/{tenantId}/users?page=0&size=20` (SUPER_ADMIN)

Returns paginated tenant users from master DB.
