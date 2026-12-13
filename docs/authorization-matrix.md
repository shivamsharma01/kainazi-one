# OWNER / MEMBER authorization matrix

Authoritative role policy for Kainazi One (Assignment Q / F-56 / P2-6). Tenant isolation is enforced independently of role: every authenticated call is scoped to the JWT tenant.

## Roles

| Role | Meaning |
|---|---|
| **OWNER** | Tenant administrator: integrations, credentials, membership, tenant lifecycle |
| **MEMBER** | Day-to-day warehouse and order operations within the tenant |

## OWNER-only

| Area | Endpoints |
|---|---|
| Channel admin | `POST/PUT /api/channels`, `PATCH /api/channels/{id}/status` |
| Marketplace credentials | `PUT /api/marketplace/connections/{id}/credentials`, `POST …/authenticate` |
| Myntra credentials / tokens / raw callback | `PUT/GET …/myntra/…/credentials`, `POST …/token/generate`, `POST …/token/refresh`, `GET …/callbacks/{eventId}/raw` |
| Courier configuration | `POST/PUT /api/courier-configurations`, `PATCH …/{id}/deactivate` |
| Members | `POST /api/users`, `PATCH /api/users/{id}/deactivate` |
| Tenant lifecycle | `PATCH /api/tenants/current/deactivate` |

## OWNER and MEMBER

| Area | Endpoints |
|---|---|
| Catalog | Product/SKU create, update, archive, list; SKU channel mappings |
| Warehouses | Create, update, status, warehouse channel mappings |
| Inventory | Receive, issue, adjust, write-off, reserve, release (manual non-order refs), balances/movements |
| Orders | Create, confirm, hold, reopen, cancel, bulk preview/action, list/get |
| Fulfillment | Create waves, pick, complete pick, pack, dispatch, cancel fulfillment, shipments list/get |
| Shipping (configured couriers) | Book, cancel booking, labels, tracking |
| Returns / RTO | Create, approve/reject/cancel, receive, inspect, complete, RTO |
| Order ops | Batches, picklists, exceptions, work queues, timelines |
| Tag Loops | Job create through complete (operational paths) |
| Marketplace ops (non-credential) | Import, push inventory/fulfillment, inbound replay (tenant-scoped) |
| Myntra operational writes | Accept/reject, inventory/catalog updates, packets/documents (not credentials) |
| Reads | Channel/courier GET, `GET /api/users/{id}`, `/api/me` |

## Explicit callouts

- **Inventory write-off / issue / adjust** are MEMBER-allowed warehouse operations (not OWNER-only). Financial approval workflows are out of scope.
- **Warehouse deactivate** is MEMBER-allowed (operational). Channel connection admin remains OWNER-only.
- **Myntra simulator** routes remain available to authenticated tenant users subject to environment guards; credentials stay OWNER-only.
- **Public Myntra callbacks** use `x-api-key`, not JWT roles.
- No separate “approver” role exists today.

## Enforcement

Controller `@PreAuthorize("hasRole('OWNER')")` on OWNER-only methods. Method security is enabled in `SecurityConfig`. Services continue to enforce tenant ownership via `TenantContext`.

Linked from [ARCHITECTURE.md](../ARCHITECTURE.md) (Authentication and tenancy). Tests: `RoleAuthorizationFlowTest`, `SellerWorkflowValidationTest.ownerOnlyOperationsRejectMemberWhileDailyOperationsStayOpenToMember`, `AccountLifecycleFlowTest.memberCannotDeactivateTenantOrOtherUsers`.
