# HRMS API Endpoint Reference

This document describes all currently implemented endpoints, why each endpoint exists, and request/response contracts.

## Global Rules

- Base URL: `http://localhost:8080`
- Authentication: `Bearer <JWT>` for all endpoints except `POST /auth/login`
- Content type: `application/json`

## Tenant Enforcement

- Tenant context not required: `/auth/**`, `/tenants/**`, `/profile/**`
- Tenant context required: everything else
- `SUPER_ADMIN` can access only `/auth/**`, `/tenants/**`, `/profile/**`

## Common Error Format

```json
{
  "timestamp": "2026-03-22T12:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation message",
  "path": "/users"
}
```

## 1) Login

### `POST /auth/login`

Why needed:
- Authenticates user and returns JWT with role + tenant routing claims.

Auth:
- Public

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
  "isFirstLogin": true
}
```

## 2) Tenant Onboarding

### `POST /tenants`

Why needed:
- Creates a tenant end-to-end: DB creation, tenant migration, tenant record, sequence row, and first ADMIN user.

Auth:
- `SUPER_ADMIN` only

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
  "createdAt": "2026-03-22T12:00:00Z",
  "adminUserId": "ACME-0001",
  "adminEmail": "owner@acme.com"
}
```

## 3) Create User

### `POST /users`

Why needed:
- Creates HR/EMPLOYEE users inside caller tenant with role hierarchy enforcement.

Auth:
- `ADMIN`, `HR`

Request:
```json
{
  "email": "emp1@acme.com",
  "password": "Emp@123!",
  "role": "EMPLOYEE",
  "designation": "Software Engineer"
}
```

Rules:
- ADMIN can create `HR`, `EMPLOYEE`
- HR can create `EMPLOYEE`
- Tenant is always taken from authenticated user context (cannot be spoofed)
- User IDs are generated as `<TENANT_CODE>-NNNN` (example `ACME-0007`)

Success (201):
```json
{
  "id": "ACME-0007",
  "email": "emp1@acme.com",
  "tenantId": "5bc319cb-fc3d-4bd8-b790-2d717f9425dc",
  "role": "EMPLOYEE",
  "designation": "Software Engineer",
  "isFirstLogin": true,
  "createdAt": "2026-03-22T12:05:00Z"
}
```

## 4) Get Users

### `GET /users`

Why needed:
- Returns tenant-scoped user directory for ADMIN/HR operations.

Auth:
- `ADMIN`, `HR`

Success (200):
```json
[
  {
    "id": "ACME-0002",
    "email": "hr@acme.com",
    "tenantId": "5bc319cb-fc3d-4bd8-b790-2d717f9425dc",
    "role": "HR",
    "designation": "HR Manager",
    "isFirstLogin": true,
    "createdAt": "2026-03-22T12:05:00Z"
  }
]
```

## 5) Update User

### `PUT /users/{id}`

Why needed:
- Allows ADMIN to maintain role/designation of users in the same tenant.

Auth:
- `ADMIN` only

Request:
```json
{
  "role": "EMPLOYEE",
  "designation": "Senior Software Engineer"
}
```

Success (200):
```json
{
  "id": "ACME-0007",
  "email": "emp1@acme.com",
  "tenantId": "5bc319cb-fc3d-4bd8-b790-2d717f9425dc",
  "role": "EMPLOYEE",
  "designation": "Senior Software Engineer",
  "isFirstLogin": true,
  "createdAt": "2026-03-22T12:05:00Z"
}
```

## 6) Change Own Password

### `PUT /profile/password`

Why needed:
- Self-service password reset flow for all logged-in users.

Auth:
- Any authenticated role (`SUPER_ADMIN`, `ADMIN`, `HR`, `EMPLOYEE`)

Request:
```json
{
  "oldPassword": "Old@123!",
  "newPassword": "New@123!"
}
```

Rules:
- Old password must match
- New password must be strong
- New password cannot equal old password
- On success, `isFirstLogin` is set to `false`

Success (200):
```json
{
  "message": "Password updated successfully"
}
```

## 7) Apply Leave

### `POST /leaves`

Why needed:
- EMPLOYEE/HR creates a leave request and assigns to immediate leader.

Auth:
- `EMPLOYEE`, `HR`

Request:
```json
{
  "fromDate": "2026-04-10",
  "toDate": "2026-04-12",
  "assignedToUserId": "ACME-0002"
}
```

Rules:
- EMPLOYEE can assign only to `HR`
- HR can assign only to `ADMIN`
- Self-assignment blocked

Success (201):
```json
{
  "id": "8a8c8946-dd14-4568-8b5a-315dc2bd60fa",
  "userId": "ACME-0007",
  "assignedToUserId": "ACME-0002",
  "fromDate": "2026-04-10",
  "toDate": "2026-04-12",
  "status": "PENDING"
}
```

## 8) Get Leaves

### `GET /leaves`

Why needed:
- Returns leave visibility by role responsibility.

Auth:
- `EMPLOYEE`, `HR`, `ADMIN`

Visibility:
- EMPLOYEE: own leaves
- HR: own leaves + leaves assigned to them
- ADMIN: leaves assigned to them

Success (200):
```json
[
  {
    "id": "8a8c8946-dd14-4568-8b5a-315dc2bd60fa",
    "userId": "ACME-0007",
    "assignedToUserId": "ACME-0002",
    "fromDate": "2026-04-10",
    "toDate": "2026-04-12",
    "status": "PENDING"
  }
]
```

## 9) Approve/Reject Leave

### `PUT /leaves/{id}/status`

Why needed:
- Assigned leader approves/rejects leave.

Auth:
- `HR`, `ADMIN`

Request:
```json
{
  "status": "APPROVED"
}
```

Rules:
- Only `assignedToUserId` can update status
- `PENDING` not allowed in update
- HR approves EMPLOYEE leave
- ADMIN approves HR leave

Success (200):
```json
{
  "id": "8a8c8946-dd14-4568-8b5a-315dc2bd60fa",
  "userId": "ACME-0007",
  "assignedToUserId": "ACME-0002",
  "fromDate": "2026-04-10",
  "toDate": "2026-04-12",
  "status": "APPROVED"
}
```
