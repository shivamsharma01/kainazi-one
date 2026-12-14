# Kainazi One architecture

This document records the application foundation: versions, layout, packages, schema, authentication, tenancy, module APIs, and tests. Delivery phases are in [docs/roadmap.md](docs/roadmap.md). Myntra PPMP V4 and Tag Loops contract detail is authoritative in [docs/integrations/myntra-ppmp-v4.md](docs/integrations/myntra-ppmp-v4.md). Order operations detail is in [docs/modules/order-operations.md](docs/modules/order-operations.md). Historical Phase 1 MVP documentation notes are superseded; see [docs/mvp-documentation-scope.md](docs/mvp-documentation-scope.md) and [docs/architecture-modular-monolith.md](docs/architecture-modular-monolith.md).

## Architectural principles

- **Modular monolith:** one Spring Boot deployable with package boundaries; do not introduce microservices unless a module needs independent scale or release cadence.
- **Marketplace adapters:** channel-specific auth, payloads, and errors live under `marketplace` (Myntra under `marketplace.myntra`). Core order/fulfillment/inventory logic stays marketplace-agnostic.
- **Canonical domain + preserve channel ids:** adapters map external payloads into shared order/inventory models and keep external identifiers / raw payloads where required.
- **External HTTP only in adapters:** marketplace and courier HTTP clients stay inside their packages; other modules call application services.
- **Tenant isolation:** tenant id always comes from the JWT / request context, never from untrusted client or marketplace payload fields.
- **Reliability:** prefer idempotent sync and dispatch paths, immutable audit/history where lifecycle changes matter, and fail closed on stock/tenant conflicts.

## Versions

| Component | Version | Reason |
| --- | --- | --- |
| Java | 21 LTS | Preferred LTS. Maven on this environment already uses Temurin 21. |
| Spring Boot | 4.2.0 | Current stable line, supports Java 21. |
| Build | Maven | Backend build, with the Maven wrapper. |
| Angular | 22 | Active support, compatible with Node 22. |
| TypeScript | 6.0 (Angular 22) | Supplied by the Angular workspace. |
| Node.js | 22 | Matches the Angular 22 support range used here. |
| MySQL | 8.4 | Database for local development and integration tests. |
| Flyway | Managed by Spring Boot 4.2 | Schema migrations. Boot 4 requires `spring-boot-starter-flyway`, plus `flyway-mysql`. |

The backend is one deployable modular monolith. Channel connection metadata, the seller product catalog, warehouses, inventory, orders, fulfillment, returns, shipping, marketplace integration (including Myntra PPMP V4 and Tag Loops), and order operations live in their own packages. Verified production partner contracts, Amazon/Flipkart adapters, production courier APIs, and refunds remain open—see the roadmap.

## Repository layout

```
README.md              setup and run
ARCHITECTURE.md        this document
docs/                  roadmap, integrations, modules, research
docker-compose.yml     MySQL 8.4 for local development
.env.example           local configuration names
backend/               Maven module com.kainazi:kainazi-one
frontend/              Angular workspace kainazi-one
```

Applications run on the host. Compose starts only MySQL, so the backend and frontend can be built and started independently.

## Backend packages

Base package: `com.kainazi.one`.

| Package | Responsibility |
| --- | --- |
| `identity` | Company registration, login, refresh, logout, current user, owner-created members. JPA entities stay in this package. Controllers return records. |
| `security` | Security filter chain, JWT issue and validation, password hashing. |
| `tenancy` | Tenant id taken from the access token and held for the request. |
| `web` | Error body and exception handling. |
| `channel` | Tenant-owned marketplace channel connections (seller accounts). Encrypted credential fields live on the connection; adapters live in `marketplace`. |
| `crypto` | Shared secret encryption (`CredentialCipher`). Used by shipping courier configs and marketplace channel credentials. |
| `storage` | Shared byte storage (`LabelStorage` / local files). Used for shipping labels and Myntra documents. |
| `marketplace` | Provider-independent marketplace adapters, sync operations, inbound events, and order ingestion into `OrderService`. Myntra PPMP V4 lives in `marketplace.myntra`; Tag Loops workbook automation in `marketplace.myntra.tagloops`. Cross-module reads go through `InventoryService` and `ChannelConnectionService`. |
| `orderops` | Seller order operations: enriched listing hooks, fulfillment batches, consolidated picklists, exceptions, activity timeline. Calls `OrderService`, `FulfillmentService`, `ReturnService`, and `MarketplaceSyncService` rather than their repositories. |
| `product` | Tenant-owned products, SKUs, and channel SKU mappings. Mappings store external identifiers only and do not publish or synchronize marketplace listings. |
| `warehouse` | Tenant-owned warehouses and channel warehouse mappings. Mappings store external location identifiers only and do not verify marketplace warehouses. |
| `inventory` | Tenant-scoped stock balances by SKU and warehouse, immutable movement history, and reservation APIs used by orders. Does not synchronize marketplace inventory. |
| `order` | Tenant-scoped sales orders, line items with catalog snapshots, status history, lifecycle transitions, and bulk actions. Reserves and releases inventory through `InventoryService`. |
| `fulfillment` | Pick, pack, and dispatch workflows for confirmed orders. Consumes reservations and deducts on-hand stock through `InventoryService.consumeReservation`. |
| `returns` | Customer returns and RTO: receiving, inspection, disposition, and restock through `InventoryService.restock`. |
| `shipping` | Courier provider abstraction, tenant courier configs, shipment booking/labels/tracking on the existing `shipments` table. Shipment rows are loaded and saved through `FulfillmentService`. Cancel, label, and tracking provider I/O run outside the database transaction (`ShippingBookingTx`). Providers today: MANUAL and MOCK only. |

Repository ownership is enforced by `ModuleBoundaryArchTest` (ArchUnit): business modules may not depend on another module's `*Repository` types. Shared `crypto` / `storage` and identity/security filters are permitted.

Entities are the persistence model. There is no second domain model beside them.

## Frontend folders

Standalone Angular application with routing and SCSS. No server-side rendering. Unit tests use Vitest, the CLI default.

| Path | Responsibility |
| --- | --- |
| `src/app/core` | Auth service, HTTP interceptor, route guard |
| `src/app/features/auth` | Register and login |
| `src/app/features/home` | Signed-in view: company, user, role, sign out, and the owner-only add-member form |
| `src/app/features/channels` | Channel connection list, create and edit form, details, and activate or deactivate actions |
| `src/app/features/products` | Product list and search, product form, product details with SKUs, and SKU details with channel mappings |
| `src/app/features/warehouses` | Warehouse list with search and status filter, create and edit form, details, and channel warehouse mappings |
| `src/app/features/inventory` | Inventory balances, receive/issue/adjust forms, reservations, and movement history |
| `src/app/features/orders` | Order list (filters, bulk actions), create/detail, batches, picklists, and exception queue |
| `src/app/features/fulfillment` | Fulfillment list/create, detail with picking, packing, and dispatch |
| `src/app/features/returns` | Returns list, customer return / RTO create, receive, inspect, and detail |
| `src/app/features/shipping` | Shipment booking, labels, tracking, and owner courier configuration |
| `src/app/features/marketplace` | Marketplace sync/events, Myntra PPMP V4 console, and Tag Loops workflow |
| `src/app/shared` | App shell, page header, status badge, alert, empty/loading primitives |
| `proxy.conf.json` | Dev server proxies `/api` to `http://localhost:8081` |

## Database

Shared database and shared schema. Tenant-owned rows carry `tenant_id`.

Migrations: `backend/src/main/resources/db/migration/V1__identity.sql` through `V21__order_activity_idempotency.sql` (twenty-one migrations). `FlywayMigrationFlowTest` asserts current version **21** on a fresh Testcontainers MySQL 8.4 database. V20 adds `idx_inventory_reservations_tenant_ref_status`. V21 clears `order_activity_events` and adds required `idempotency_key` (unique per tenant).

| Table | Contents |
| --- | --- |
| `tenants` | UUID id, name, unique slug, status, timestamps |
| `users` | UUID id, tenant id, globally unique email, password hash, display name, role (`OWNER` or `MEMBER`), status, timestamps |
| `refresh_tokens` | UUID id, user id, family id, token hash, expiry, revoked-at |
| `channel_connections` | UUID id, tenant id, channel type (incl. MOCK for tests), display name, optional external account id, status, encrypted credentials, auth/sync health, timestamps |
| `products` | UUID id, tenant id, name, optional description, optional brand, status (`ACTIVE` or `ARCHIVED`), timestamps |
| `skus` | UUID id, product id, tenant id, seller SKU code unique within the tenant, optional barcode, optional variant attributes, status (`ACTIVE` or `ARCHIVED`), timestamps |
| `channel_sku_mappings` | UUID id, tenant id, SKU id, channel connection id, optional external product id, external SKU id unique within the connection, status (`ACTIVE` or `INACTIVE`), timestamps |
| `warehouses` | UUID id, tenant id, name, code unique within the tenant, optional description, address fields, optional contact fields, status (`ACTIVE` or `INACTIVE`), timestamps |
| `channel_warehouse_mappings` | UUID id, tenant id, warehouse id, channel connection id, external warehouse id unique within the connection, optional external warehouse name, status (`ACTIVE` or `INACTIVE`), timestamps |
| `inventory_balances` | UUID id, tenant id, SKU id, warehouse id, on-hand quantity, reserved quantity, optimistic lock version, timestamps. Unique per tenant + SKU + warehouse. Available quantity is derived as on-hand minus reserved. |
| `inventory_movements` | Immutable stock history: UUID id, tenant id, SKU id, warehouse id, balance id, movement type, quantity, on-hand and reserved before/after, optional reason and reference id, performing user id, created-at. No update or delete API. |
| `inventory_reservations` | Reservation rows keyed by tenant, SKU, warehouse, and reference id. Active reservations are unique via a generated `active_ref` column so released references can be reused later. |
| `orders` | Tenant order header: channel connection, optional external order id, internal number, source (`MANUAL`/`CHANNEL`), status, customer and address fields, decimal money totals, optimistic lock version, timestamps. |
| `order_items` | Line items with SKU and warehouse, seller SKU code and product name snapshots, quantity, decimal prices, and line total. |
| `order_status_history` | Immutable status transitions with previous/new status, reason, performing user, and timestamp. |
| `fulfillments` | Fulfillment header for an order: number, status, created-by, timestamps. |
| `fulfillment_items` | Quantities requested/picked/packed/dispatched per order item, SKU, and warehouse. |
| `pick_tasks` | Warehouse pick work for fulfillment items. |
| `packages` / `package_items` | Packages and allocated packed quantities. |
| `shipments` | Internal shipment records keyed uniquely by package for dispatch idempotency. Extended with booking fields (no second shipment table). |
| `fulfillment_status_history` | Immutable fulfillment status transitions. |
| `returns` | Customer return / RTO header: number, order, optional fulfillment/shipment, type, status, reason, timestamps. |
| `return_items` | Requested/received/accepted/rejected/restocked quantities, disposition, receiving warehouse. |
| `return_status_history` | Immutable return status transitions. |
| `return_item_history` | Receive / inspect / restock audit events per return item. |
| `courier_configurations` | Tenant courier provider configs (MANUAL/MOCK), encrypted credentials ciphertext, capabilities, environment. |
| `shipment_labels` | Label metadata and storage keys (PDF files on local disk for development). |
| `shipment_tracking_events` | Normalized tracking timeline with MANUAL/API/WEBHOOK source. |
| `shipping_provider_requests` | Provider call audit + idempotency keys. |
| `marketplace_sync_operations` | Inbound/outbound sync jobs with idempotency, attempts, sanitized errors. |
| `marketplace_sync_attempts` | Per-attempt history for sync operations. |
| `marketplace_inbound_events` | Deduplicated inbound marketplace events with processing status. |
| `myntra_order_links` | Explicit sellerOrderId ↔ internal order links for a Myntra connection. |
| `myntra_packet_refs` | Packet/tracking references from RTD and packet retrieval. |
| `myntra_documents` | Invoice/shipping-label bytes via LabelStorage. |
| `myntra_callback_payloads` | Full raw bodies for captured Myntra callbacks. |
| `order_activity_events` | Sanitized operational timeline for orders. |
| `order_exceptions` / `order_exception_history` | Exception queue and resolution history. |
| `fulfillment_batches` / `fulfillment_batch_orders` | Warehouse-scoped fulfillment batches and membership. |
| `myntra_tag_loop_templates` | Cached official Tag Loop template metadata and storage keys per connection. |
| `myntra_tag_loop_jobs` / related row & assignment tables | Tag Loop workbook jobs, parsed rows, seller-confirmed sequences, and reserved values (V13). |

A person belongs to one company. Login uses email and password, so the client does not send a tenant id.

Hibernate validates the schema. It does not create tables.

## Authentication and tenancy

- Access token: HMAC-SHA256 JWT, 15 minutes, claims `sub`, `tenantId`, `role`, and `email`. The secret comes from `KAINAZI_JWT_SECRET` / `kainazi.jwt.secret` and must be at least 32 bytes. The default configuration has no development secret; startup fails closed if the secret is missing, too short, or a known local placeholder while `kainazi.secrets.allow-development-defaults` is false. The `local` profile supplies development defaults for local work only.
- Refresh token: random value, stored only as a SHA-256 hash, sent as an httpOnly `SameSite=Lax` cookie on path `/api/auth`, rotated on refresh, and revoked on logout. `Secure` follows `kainazi.auth.refresh-cookie-secure` (false for local/test HTTP; **true** on the `prod` profile).
- Refresh rotation is atomic: a conditional `UPDATE` claims the active row (`revoked_at IS NULL` and unexpired) before issuing a replacement in the same transaction, so concurrent refresh requests cannot both mint valid descendants.
- Token families: each login/register starts a `family_id`. Rotations keep the same family. Reuse of a previously rotated token after `kainazi.auth.refresh-reuse-family-revoke-after` revokes that family only (not other users or other login families).
- Failed logins are throttled per normalized-email hash (`kainazi.auth.login-max-failures` within `login-failure-window`) with a bounded in-memory map. This is a **single-instance** interim control—each app node tracks its own counters.
- The API does not accept a client tenant header. Queries use the tenant id from the access token.
- An `OWNER` can create a `MEMBER` in the same tenant. A member who calls that endpoint receives 403.
- **Role matrix (Assignment Q / F-56 / P2-6):** OWNER-only for channel/courier/marketplace credential admin, member invite/deactivate, and tenant deactivate. OWNER and MEMBER share catalog, warehouse, inventory, orders, fulfillment (including cancel), shipping against configured couriers, returns/RTO, order-ops, and Tag Loop operational paths. Authoritative endpoint matrix: [docs/authorization-matrix.md](docs/authorization-matrix.md). Automated evidence: `RoleAuthorizationFlowTest`, `SellerWorkflowValidationTest.ownerOnlyOperationsRejectMember…`, `AccountLifecycleFlowTest`.
- A user in another tenant is not readable. The API returns 404.
- Passwords are hashed with BCrypt and must be 8 to 72 characters.
- Public routes: register, login, refresh, logout, actuator health, and `/error`. Other routes require a valid access token.
- CORS allows `http://localhost:4200` when the API is called directly. Local browser use goes through the Angular dev proxy.

### HTTP error contract

API failures return JSON (never stack traces or SQL):

```json
{
  "error": "Human-readable message",
  "status": 400,
  "code": "VALIDATION_FAILED",
  "fieldErrors": [{ "field": "email", "message": "must be a well-formed email address" }],
  "requestId": "uuid"
}
```

`error` is the message (kept for existing clients). `code` is stable. `fieldErrors` and `requestId` are omitted when empty. Responses also set `X-Request-Id`. `RequestIdFilter` puts `requestId` into MDC (plus `tenantId`/`userId` after JWT authentication) and clears MDC after each request so servlet threads cannot leak context. Console logging includes those MDC keys.

| Situation | Status | Typical `code` |
| --- | ---: | --- |
| Invalid / malformed input | 400 | `BAD_REQUEST` / `VALIDATION_FAILED` |
| Missing/invalid/expired authentication | 401 | `UNAUTHENTICATED` |
| Authenticated but insufficient permissions | 403 | `FORBIDDEN` |
| Missing resource or cross-tenant access | 404 | `NOT_FOUND` |
| Business conflict / duplicate | 409 | `CONFLICT` |
| Oversized upload / body | 413 | `PAYLOAD_TOO_LARGE` |
| Unsupported media type | 415 | `UNSUPPORTED_MEDIA_TYPE` |
| Unexpected failure | 500 | `INTERNAL_ERROR` |

Multipart limits are `spring.servlet.multipart.max-file-size` / `max-request-size` = **5MB**, matching Tag Loop workbook uploads. The Angular `authInterceptor` refreshes only on HTTP 401 and replays only safe methods (`GET`/`HEAD`/`OPTIONS`); 403/404/409/413/500 never trigger session refresh. `AuthService.refresh()` shares one in-flight promise per tab so simultaneous 401s do not fan out into multiple `/api/auth/refresh` calls.

Company slugs are derived from the company name. If a slug is already taken, a numeric suffix is appended.

## Channel management

The `channel` package owns `channel_connections`. It does not read identity repositories. Tenant id always comes from the authenticated request context.

Supported channel types are `MYNTRA`, `AMAZON`, `FLIPKART`, and `MOCK` (enabled only when `kainazi.marketplace.mock.enabled=true`, which the `local` and test profiles set). Additional production types can be added to the enum, the database check constraint, and the connection form without changing identity or tenant code.

A tenant may store several connections of the same channel type. When an external account id is present, it must be unique for that tenant and channel type. Blank external account ids are stored as null, and MySQL allows more than one null in that unique key.

Statuses are `PENDING`, `ACTIVE`, `INACTIVE`, and `ERROR`. A new connection starts as `PENDING`. Owners may set `ACTIVE` or `INACTIVE`. These statuses are administrative. They do not mean a marketplace account has been authorized.

| Method | Path | Access |
| --- | --- | --- |
| GET | `/api/channels?page=0&size=20` | Authenticated owner or member. Page size is 1 to 100. |
| POST | `/api/channels` | Owner |
| GET | `/api/channels/{id}` | Authenticated owner or member |
| PUT | `/api/channels/{id}` | Owner. Updates display name and external account id. Channel type stays fixed. |
| PATCH | `/api/channels/{id}/status` | Owner. Body status is `ACTIVE` or `INACTIVE`. |

Unauthenticated requests return 401. A member who creates, updates, or changes status receives 403. A connection that belongs to another tenant returns 404.

List responses contain `items`, `page`, `size`, `totalItems`, and `totalPages`.

## Product and SKU management

The `product` package owns `products`, `skus`, and `channel_sku_mappings`. Tenant id always comes from the authenticated request context. A client-supplied tenant id is ignored.

Each seller has an independent catalog. A product can have several SKUs, and each SKU belongs to one product. Seller SKU codes are unique within a tenant, including archived codes. Products and SKUs are archived rather than deleted. Archiving a product cascades to its SKUs. `requireActiveSku` admits a SKU only when both the SKU and its parent product are `ACTIVE` (new orders, reservations, stock-in/out/adjust, fulfillment ensure-reserve). Return restock and write-off use `getSku` so archived SKUs remain correctable.

A channel SKU mapping links one internal SKU to one channel connection owned by the same tenant. The same internal SKU may map to several connections. An external SKU id must be unique within one channel connection. Mapping is allowed for any connection owned by the tenant, including `PENDING` and `ACTIVE` records. Creating a mapping does not publish, synchronize, or verify the product on a marketplace.

`OWNER` and `MEMBER` can create, view, update, and archive products and SKUs, and both can manage mappings. Channel connection administration stays owner-only.

| Method | Path | Access |
| --- | --- | --- |
| GET | `/api/products?q=&page=0&size=20` | Authenticated owner or member. `q` searches product name. |
| POST | `/api/products` | Authenticated owner or member |
| GET | `/api/products/{id}` | Authenticated owner or member |
| PUT | `/api/products/{id}` | Authenticated owner or member |
| PATCH | `/api/products/{id}/archive` | Authenticated owner or member |
| GET | `/api/products/{productId}/skus` | Authenticated owner or member |
| POST | `/api/products/{productId}/skus` | Authenticated owner or member |
| GET | `/api/skus?q=&page=0&size=20` | Authenticated owner or member. `q` searches seller SKU code. |
| GET | `/api/skus/{id}` | Authenticated owner or member |
| PUT | `/api/skus/{id}` | Authenticated owner or member |
| PATCH | `/api/skus/{id}/archive` | Authenticated owner or member |
| GET | `/api/skus/{skuId}/mappings` | Authenticated owner or member |
| POST | `/api/skus/{skuId}/mappings` | Authenticated owner or member |
| PUT | `/api/sku-mappings/{id}` | Authenticated owner or member |
| DELETE | `/api/sku-mappings/{id}` | Authenticated owner or member. Removes the mapping record. |

Unauthenticated requests return 401. A product, SKU, mapping, or channel connection that belongs to another tenant returns 404.

## Warehouse management

The `warehouse` package owns `warehouses` and `channel_warehouse_mappings`. Tenant id always comes from the authenticated request context. A client-supplied tenant id is ignored.

Each seller can keep several warehouses. Warehouse codes are unique within a tenant, and different tenants may reuse the same code. Warehouses are activated or deactivated rather than deleted. Inactive warehouses cannot receive new inventory operations (including return restock and write-off). Deactivating a warehouse is rejected (`409`) while it still has open fulfillment work, on-hand stock, or reserved quantity—stock is never silently moved.

A channel warehouse mapping links one internal warehouse to one channel connection owned by the same tenant. The same internal warehouse may map to several connections. An external warehouse id must be unique within one channel connection. Mapping is allowed for any connection owned by the tenant, including `PENDING` and `ACTIVE` records. Creating a mapping does not verify or synchronize a marketplace warehouse.

`OWNER` and `MEMBER` can create, view, update, and change warehouse status, and both can manage warehouse mappings. Channel connection administration stays owner-only.

| Method | Path | Access |
| --- | --- | --- |
| GET | `/api/warehouses?q=&status=&page=0&size=20` | Authenticated owner or member. `q` searches name or code. `status` filters `ACTIVE` or `INACTIVE`. |
| POST | `/api/warehouses` | Authenticated owner or member |
| GET | `/api/warehouses/{id}` | Authenticated owner or member |
| PUT | `/api/warehouses/{id}` | Authenticated owner or member |
| PATCH | `/api/warehouses/{id}/status` | Authenticated owner or member. Body status is `ACTIVE` or `INACTIVE`. |
| GET | `/api/warehouses/{warehouseId}/mappings` | Authenticated owner or member |
| POST | `/api/warehouses/{warehouseId}/mappings` | Authenticated owner or member |
| PUT | `/api/warehouse-mappings/{id}` | Authenticated owner or member |
| DELETE | `/api/warehouse-mappings/{id}` | Authenticated owner or member. Removes the mapping record. |

Unauthenticated requests return 401. A warehouse, mapping, or channel connection that belongs to another tenant returns 404. List responses include `mappingCount` for each warehouse.

## Inventory management

The `inventory` package owns `inventory_balances`, `inventory_movements`, and `inventory_reservations`. Tenant id and performing user id always come from the authenticated request context. Client-supplied tenant ids are ignored.

### Stock quantities

| Quantity | Meaning |
| --- | --- |
| On-hand (physical) | Units physically present in the warehouse for that SKU. |
| Reserved | Units held for a reservation reference (future order id or similar). Reservations do not change on-hand. |
| Available | `on-hand − reserved`. Used for new issues and new reservations. |

Database constraints keep on-hand and reserved non-negative and reserved no greater than on-hand. Application logic also rejects stock-outs that would leave on-hand below reserved.

### Movements

Movements are append-only. Supported types: `OPENING_STOCK`, `STOCK_IN`, `STOCK_OUT`, `ADJUSTMENT_IN`, `ADJUSTMENT_OUT`, `RESERVATION`, `RESERVATION_RELEASE`, `ORDER_DEDUCTION` (package dispatch), `CUSTOMER_RETURN`, and `RTO_RESTOCK` (approved restock via `restock`). The first receipt against an empty balance is recorded as `OPENING_STOCK`. Reservation and release movements change reserved quantity only, so physical stock is not double-counted.

### Business rules

- Every operation is tenant-scoped from the JWT.
- SKU ownership and warehouse ownership are validated through product and warehouse services.
- Archived SKUs and inactive warehouses cannot receive new stock operations or reservations.
- Quantities on movement requests must be positive whole numbers.
- Adjustments require a meaningful reason.
- Stock-out and adjustment-out cannot reduce on-hand below reserved.
- Reservations cannot exceed available quantity and cannot duplicate an active reference for the same SKU and warehouse.
- Releases apply only to an active reservation and cannot release more than that reservation's quantity.
- Generic `POST /api/inventory/reservations/release` rejects references that match an existing sales order id for the tenant (HTTP 409). Order-owned stock must be released through order cancellation (or consumed through fulfillment dispatch).

### Concurrency and locking

Inventory correctness under concurrent requests relies on pessimistic row locks, a deterministic lock order, and insert-if-absent balance creation—not distributed locks.

| Concern | Strategy |
| --- | --- |
| Balance updates | `SELECT … FOR UPDATE` on `inventory_balances` (tenant + SKU + warehouse) before mutating on-hand or reserved. Balances also carry `@Version` as a secondary guard. |
| Reservation release / consume | Lock the **balance first**, then lock the matching **ACTIVE** reservation with `SELECT … FOR UPDATE`, re-read status under that lock, then transition. Only one concurrent request can successfully release or consume an ACTIVE reservation; losers get HTTP 409. |
| Multi-item ops | Sort lock targets by `(skuId, warehouseId)` ascending via `InventoryLockKeys` before acquiring balance locks. Applied in order confirmation aggregates, `releaseAllForReference`, and fulfillment dispatch consumption. Cross-aggregate: lock the order (or return) row first, then inventory balances in key order. Do not hold locks across external HTTP. |
| First-time balance | `INSERT IGNORE` of a zero-quantity row in a short `REQUIRES_NEW` transaction (`InventoryBalanceInitializer`), then `SELECT … FOR UPDATE` in the caller transaction. Avoids catch-and-retry after uniqueness failure (which would mark the JPA TX rollback-only) and avoids holding uniqueness/gap locks across the full stock movement. Tenant/SKU/warehouse uniqueness remains enforced. |
| Deadlocks / lock wait | Safe rollback; `OptimisticLockingFailureException` / `PessimisticLockingFailureException` map to HTTP 409 (`CONFLICT`) with a generic concurrent-update message. Unexpected integrity failures map to 500; classified duplicates/FK/CHECK map to 409 without leaking SQL. |

#### Aggregate-level concurrency

- **Order / fulfillment:** order-row `FOR UPDATE` + `@Version`, package-row lock on dispatch, cancel↔fulfillment coordination, and concurrent confirm/cancel/fulfillment/pick-complete coverage (Assignments E/Q/Z).
- **Returns:** return-row `FOR UPDATE` + `@Version`; concurrent inspect and complete/restock verified against persisted stock and return state (Assignment Z).
- **List queries:** tenant/status/warehouse filters apply in JPQL before pagination; sorts use `PageSorts` with an `id` tie-breaker. Order/fulfillment list enrichment batches warehouse names and fulfillment statuses (Assignment Z).

`OWNER` and `MEMBER` can perform normal inventory operations, matching product and warehouse conventions.

| Method | Path | Access |
| --- | --- | --- |
| GET | `/api/inventory/balances?skuId=&warehouseId=&page=0&size=20` | Authenticated owner or member |
| GET | `/api/inventory/balances/{id}` | Authenticated owner or member |
| GET | `/api/inventory/skus/{skuId}/balances` | Authenticated owner or member |
| GET | `/api/inventory/warehouses/{warehouseId}/balances` | Authenticated owner or member |
| POST | `/api/inventory/receive` | Authenticated owner or member |
| POST | `/api/inventory/issue` | Authenticated owner or member |
| POST | `/api/inventory/adjust` | Authenticated owner or member. Requires `direction` (`ADJUSTMENT_IN` or `ADJUSTMENT_OUT`) and `reason`. |
| POST | `/api/inventory/reservations` | Authenticated owner or member |
| POST | `/api/inventory/reservations/release` | Authenticated owner or member |
| GET | `/api/inventory/movements?skuId=&warehouseId=&movementType=&referenceId=&page=0&size=20` | Authenticated owner or member |

Unauthenticated requests return 401. A balance, SKU, warehouse, or reservation that belongs to another tenant returns 404. Conflict cases such as insufficient stock or duplicate active reservations return 409.

### Known limitations

- Marketplace inventory synchronization (Myntra, Amazon, Flipkart) is out of scope.
- There is no purchase-order or supplier stock flow yet.
- Manual inventory reservation UI remains available for foundation testing; orders use the order UUID as the reservation reference.
- Confirmation still only reserves stock. Physical deduction happens at package dispatch via `ORDER_DEDUCTION`.

## Order management

The `order` package owns `orders`, `order_items`, and `order_status_history`. Tenant id and performing user always come from the authenticated request context.

### Model decisions

- Every order, including manual ones, requires a tenant-owned **ACTIVE** channel connection so marketplace-imported and manual orders share one model. Creating an order against a non-`ACTIVE` connection returns `409` and creates no order, items, or reservations. Existing orders remain accessible after a channel is later deactivated. Marketplace import already required `ACTIVE` via `requireActiveOwnedEntity`; `createInternal` enforces the same rule for the manual path.
- Each line item requires a warehouse id so confirmation can reserve stock through `InventoryService`.
- Product name and seller SKU code are snapshotted on the line item.
- Monetary fields use `DECIMAL(19,2)` / `BigDecimal`. The API recalculates line totals, subtotal, and order total; client totals are not trusted.
- Entity class is `SalesOrder` mapped to table `orders` (JPQL `Order` is reserved).

### Lifecycle

Statuses: `NEW`, `ON_HOLD`, `CONFIRMED`, `PROCESSING`, `PARTIALLY_FULFILLED`, `FULFILLED`, `CANCELLED`.

| From | To |
| --- | --- |
| NEW | ON_HOLD, CONFIRMED, CANCELLED |
| ON_HOLD | NEW (reopen), CONFIRMED, CANCELLED |
| CONFIRMED | PROCESSING, CANCELLED |
| PROCESSING | PARTIALLY_FULFILLED, FULFILLED, CANCELLED |
| PARTIALLY_FULFILLED | FULFILLED, CANCELLED |
| FULFILLED / CANCELLED | (none) |

Dedicated endpoints perform transitions. There is no generic status update API. Every transition appends immutable history.

**ON_HOLD → CONFIRMED** is an intentional product rule: sellers may confirm a held order directly (which reserves stock). `POST …/reopen` returns the order to `NEW` without confirming. Do not remove either path without a product-owner decision.

### Concurrency and cancellation coordination

| Concern | Strategy |
| --- | --- |
| Order lifecycle mutations | `SELECT … FOR UPDATE` on the tenant-scoped order row (`findByIdAndTenantIdForUpdate`) before confirm/cancel/hold/release/processing/fulfillment create. Orders also carry `@Version` as a secondary guard. |
| Lock ordering | **Order row first**, then inventory locks sorted by `(skuId, warehouseId)`. Inventory locking alone does not protect the order aggregate. |
| Confirm ∥ cancel | Only one transition succeeds; the loser gets HTTP 409 (lifecycle rejection or lock conflict). |
| Warehouse reassignment | Allowed only for `NEW` / `ON_HOLD` orders with no active reservations and no non-cancelled fulfillments. Otherwise HTTP 409 (avoids stranded reservations). |
| Cancel with open fulfillment | Open fulfillments with no dispatched qty → `CANCELLED`. Already-`DISPATCHED` fulfillments are left intact (history retained). Cancel is rejected (409) if a non-terminal fulfillment already has dispatched qty. Then ACTIVE reservations are released and the order becomes `CANCELLED`. Partially fulfilled remainder cancel is supported; inventory already consumed by dispatch is not reversed. |
| Optimistic conflicts | `OptimisticLockingFailureException` / `PessimisticLockingFailureException` map to HTTP 409. |

### Inventory integration

- Confirmation aggregates quantities by SKU + warehouse and calls `InventoryService.reserve` with reference id = order UUID.
- Reservation runs in the same transaction as the status change. Failure rolls back both.
- Hold does not reserve. Confirming from ON_HOLD reserves.
- Cancelling CONFIRMED / PROCESSING / PARTIALLY_FULFILLED releases only ACTIVE reservations. Already consumed dispatch quantities stay deducted.
- Release no longer requires an active SKU or warehouse so cancellations still work after archive/deactivation.
- Duplicate confirmation is blocked by lifecycle rules and by rejecting when active reservations already exist for the order reference.
- `InventoryService.consumeReservation` atomically reduces reserved and on-hand, marks reservation CONSUMED (or reduces remaining ACTIVE quantity), and records `ORDER_DEDUCTION`.

### Bulk actions

`POST /api/orders/bulk-action` accepts up to 50 order ids and actions including `CONFIRM`, `HOLD`, `RELEASE_HOLD`, `MOVE_TO_PROCESSING`, `CANCEL`, `ASSIGN_WAREHOUSE`, `ADD_TO_BATCH`, and `EXPORT`. Each order runs in its own transaction via a self-invoked service proxy and uses the same lifecycle validation as individual endpoints. The response lists per-order success/failure and message. One failure does not roll back other successful orders.

### APIs

| Method | Path | Access |
| --- | --- | --- |
| GET | `/api/orders?q=&status=&channelConnectionId=&source=&fromDate=&toDate=&sort=&page=&size=` | Authenticated owner or member |
| GET | `/api/orders/{id}` | Authenticated owner or member |
| POST | `/api/orders` | Authenticated owner or member (manual create, starts NEW) |
| POST | `/api/orders/{id}/confirm` | Authenticated owner or member |
| POST | `/api/orders/{id}/hold` | Authenticated owner or member |
| POST | `/api/orders/{id}/reopen` | Authenticated owner or member (ON_HOLD → NEW) |
| POST | `/api/orders/{id}/cancel` | Authenticated owner or member (reason required) |
| GET | `/api/orders/{id}/history` | Authenticated owner or member |
| POST | `/api/orders/bulk-action` | Authenticated owner or member |

### Known limitations

- Manual create API creates `MANUAL` orders only. Channel imports go through the marketplace package (`createChannelImport` / MOCK seed / Myntra flows)—not through `POST /api/orders`.
- Broad marketplace polling and fully verified production callback→order mapping remain incomplete; see the Myntra integration doc for gaps.

## Fulfillment

The `fulfillment` package owns pick/pack/dispatch for confirmed orders. It calls `OrderService` and `InventoryService` only.

### Workflow

1. Create fulfillment from a fulfillable order (CONFIRMED / PROCESSING / PARTIALLY_FULFILLED), respecting each order item warehouse and outstanding quantities.
2. Pick tasks record quantities; completing with less than requested marks SHORT. Unpicked reserved stock is not auto-released.
3. Create packages, allocate picked quantities, mark packed.
4. Dispatch a packed package: lock the package row (`FOR UPDATE`), create shipment (unique per package), `consumeReservation` per SKU/warehouse aggregate, update dispatched quantities, sync order progress.

Pick/pack/dispatch reject cancelled orders and cancelled fulfillments (HTTP 409). Concurrent fulfillment creation serializes on the order-row lock from `requireFulfillableOrder`. Duplicate dispatch returns 409 (exists check + unique shipment per package + package lock).

### APIs

| Method | Path |
| --- | --- |
| GET | `/api/fulfillments` |
| POST | `/api/orders/{orderId}/fulfillments` |
| GET | `/api/fulfillments/{id}` |
| GET | `/api/fulfillments/{id}/history` |
| GET | `/api/fulfillments/{id}/pick-tasks` |
| POST | `/api/pick-tasks/{id}/pick` |
| POST | `/api/pick-tasks/{id}/complete` |
| POST | `/api/fulfillments/{id}/cancel` |
| POST/GET | `/api/fulfillments/{id}/packages` |
| POST | `/api/packages/{id}/items` |
| PUT | `/api/packages/{id}` |
| POST | `/api/packages/{id}/pack` |
| POST | `/api/packages/{id}/dispatch` |
| GET | `/api/shipments`, `/api/shipments/{id}` |

### Short pick and multi-wave reservations (F-04)

- On pick-task **complete**, any shortfall (`requested − picked`) is released from the **order-owned** reservation (`referenceId = orderId`) and the fulfillment line’s `requestedQuantity` is clamped to picked so outstanding quantity frees for a later wave.
- Picked quantity stays reserved until dispatch consumes it through the existing inventory path.
- A later fulfillment wave calls `InventoryService.ensureReservedQuantity` for held undispicked + new demand; insufficient stock returns 409 without mutating the prior wave.
- Release happens only on persisted pick completion (not on opening or editing a pick task). Repeated complete is rejected by pick-task status.

### Individual fulfillment cancellation (P1-3)

- `POST /api/fulfillments/{id}/cancel` cancels one fulfillment when status is CREATED/PICKING/PICKED/PACKING/PACKED and no line has `dispatchedQuantity > 0`. DISPATCHED → 409. Repeated cancel is idempotent.
- Releases only that fulfillment’s undispicked requested quantity from the order reservation; does **not** cancel the sales order.
- Order status is resynced from persisted dispatched totals (`syncFulfillmentProgress`). With zero dispatched and no active wave, the order remains `PROCESSING` (still fulfillable). Partial dispatch elsewhere keeps `PARTIALLY_FULFILLED`.

### Known limitations

- Dispatch creates the shipment only; courier booking is a separate shipping step.
- Consolidated picklists for warehouse batches live in `orderops` (Phase 6), not as a separate WMS pick-wave engine.
- Cancelling a fulfillment does not revert order status to `CONFIRMED` (no `PROCESSING → CONFIRMED` transition); replacement waves proceed from `PROCESSING` / `PARTIALLY_FULFILLED`.
- Cancelling a packed, undispatched fulfillment releases its remaining reservation only; `onHand` is unchanged (reservation release ≠ physical return to sellable shelf stock).
- A zero-quantity short pick clamps `requestedQuantity` to 0 (allowed since Flyway V19) and releases the full line reservation; packing is rejected until a new wave picks stock.
- Reservations remain order-scoped (not fulfillment-scoped); ownership of reserved qty is derived from undispicked requested on non-cancelled fulfillments.

## Marketplace integration foundation

The `marketplace` package reuses `channel_connections` as marketplace seller accounts. It does not create a parallel account table or a second order store.

### Design notes

- Credentials are stored on `channel_connections` (AES-GCM via shared `CredentialCipher` / `KAINAZI_SECRETS_KEY`).
- `OrderService.createChannelImport` creates `OrderSource.CHANNEL` orders without confirming or reserving stock.
- External SKU/warehouse ids must map through ACTIVE channel mappings; unmapped values return 422.
- Duplicate external order ids are unique per channel connection (`uk_orders_channel_external_id`).
- MOCK demonstrates ingest/events/outbound when enabled; seeded mock orders are scoped by tenant + connection + external order id and bounded in memory. **MYNTRA** implements PPMP V4 under `marketplace.myntra`; **AMAZON/FLIPKART** remain stubs.
- Inbound event tenant ownership comes from the authenticated connection, never from an untrusted payload tenant id. Raw Myntra callbacks dedupe on a body digest (`externalEventId=raw:<sha256>`).
- Myntra connection base URLs are validated against `kainazi.myntra.allowed-base-url-hosts` and resolved destination IPs (loopback/private/link-local and similar destinations are rejected unless an explicit local/test exception applies). Destination IPs are re-checked immediately before each outbound request.
- Full Myntra API matrix, Mockify vs production gaps, callback limitations, and Tag Loops rules: [docs/integrations/myntra-ppmp-v4.md](docs/integrations/myntra-ppmp-v4.md).

### Entry points

| Area | Location |
| --- | --- |
| Shared marketplace APIs | `/api/marketplace/adapters`, `/connections/{id}/credentials`, sync-operations, inbound-events, import/push helpers, MOCK seed/events |
| Myntra PPMP V4 | `/api/marketplace/myntra/...` (OWNER for credentials/token/raw callback); public callback `POST /api/marketplace/myntra/callbacks/{connectionId}` with per-connection `x-api-key` (always required) |
| Tag Loops workbook | Package `marketplace.myntra.tagloops`; API under `/api/marketplace/myntra/connections/{id}/tag-loops/...`; UI `/marketplace/myntra/:connectionId/tag-loops`. Portal upload of the finished file remains manual. |
| Frontend | `/marketplace`, `/marketplace/myntra`, `/marketplace/myntra/:connectionId`, Tag Loops route above |

#### Tag Loop concurrency and integrity

| Concern | Strategy |
| --- | --- |
| Job mutations | Tenant-scoped `SELECT … FOR UPDATE` on `myntra_tag_loop_jobs` for import/template/assign/generate/reupload/complete. |
| Completed jobs | Terminal: no reopen, reupload, source reload, or second complete (HTTP 409). |
| Assignment reservation | Hard conflict at assign if value already reserved; defensive re-check at generate/complete; unique `(tenant, connection, value)`. |
| Failed reupload | Keeps prior status (usually `GENERATED`) with `reuploadMatch=false`; completion rejected until a matching reupload. |
| Workbook download | Only when status is `GENERATED` / `REUPLOAD_VALIDATED` / `COMPLETED` and a current storage key exists; reassignment clears generated artifacts. |
| Source reimport | Flush/clear delete of rows then insert; avoids transient unique violations on `(job_id, source_row_number)`. |
| Overrides | Request overrides > persisted `sellerEdited` > sequence from `startTagLoop`. |
| `FAILED` / `EXCLUDED` | Present in schema; unused by current APIs (documented, not invented workflows). |

### Deployment requirements

- Set unique `KAINAZI_JWT_SECRET` and `KAINAZI_SECRETS_KEY` (each at least 32 bytes). Do not reuse local development placeholders. Prefer `SPRING_PROFILES_ACTIVE=prod`.
- Do not log decrypted credentials, authorization headers, or secret values in exceptions.
- Keep `kainazi.marketplace.mock.enabled=false` outside local/test.
- Configure `kainazi.myntra.allowed-base-url-hosts` to include verified partner hosts; keep `allow-local-destinations=false` in production.
- Myntra callbacks always require a configured per-connection `callbackApiKey` / `x-api-key`; do not invent signature rules. PRODUCTION connections require verified `productionBaseUrl` and refuse Mockify simulator APIs.
- Operational runbook (env catalog, health probes, backups, Compose deploy, single-instance limits): [docs/operations.md](docs/operations.md).

## Shipping and courier foundation

The `shipping` package extends the existing `shipments` row created on package dispatch. It does not introduce a competing shipment lifecycle.

### Design notes / conflicts resolved

- Shipments are still created only on dispatch (`booking_status=NOT_BOOKED`). Booking is optional and provider-driven.
- Logistics `status` and `booking_status` are separate so a failed provider call cannot claim a shipment was booked.
- Credential JSON is AES-GCM encrypted with `kainazi.secrets.encryption-key` / `KAINAZI_SECRETS_KEY`. Responses expose only `credentialsConfigured`.
- Label bytes use `LabelStorage` (local directory `kainazi.shipping.storage-dir` / `KAINAZI_SHIPPING_STORAGE`, implemented as `LocalFileLabelStorage`). Clients never receive filesystem paths. Storage is **host/volume-local**; multi-host active/active without shared storage is not supported (see [docs/operations.md](docs/operations.md)).
- Providers today: `MANUAL` and `MOCK` only. Production courier APIs (Shiprocket, Delhivery, etc.) are **not** implemented. Real couriers can implement `CourierProvider` without changing fulfillment.

### Marketplace sync and shipping reliability (Assignment H / V16)

- **Sync transaction boundaries:** `MarketplaceSyncTx` commits PENDING→PROCESSING (with DB lease) and SUCCESS/FAILED in `REQUIRES_NEW` transactions. External HTTP runs outside those commits so FAILED history survives API errors. Outbound import/push services are not wrapped in a long outer DB transaction.
- **PROCESSING lease:** `processing_lease_expires_at` / `processing_owner` (default 15 minutes). Concurrent claim of an active lease returns 409. Expired leases are recovered to persisted `RETRY_SCHEDULED` (`LEASE_EXPIRED`) **without** automatically re-invoking non-idempotent HTTP. APIs expose that status as `FAILED_RETRYABLE` (no scheduler). A later API call with the same idempotency key starts a new attempt explicitly.
- **Inbound events:** Persisted before processing; failures keep the row (`FAILED`). `ORDER_UPDATED` is `IGNORED` (unsupported — no verified payload→order mapping) and is **not** replayed as a transient failure. Raw `*_RAW` Myntra captures are classified `IGNORED` after persist (no order/cancel/return mutation). Replay is eligible for `FAILED`/`RECEIVED` and for stale `PROCESSING` (15 minutes via `updated_at`, no extra column/scheduler). `SUCCEEDED`/`IGNORED`/`*_RAW` cannot be replayed. Order-import replay reuses inbound idempotency keys. Concurrent duplicate raw bodies share `uk_mkt_event_external`.
- **Exceptions queue:** Actionable marketplace sync and courier booking failures open `order_exceptions` keyed by `source_reference` so retries do not duplicate OPEN rows.
- **Tracking monotonicity:** Raw tracking events are retained; derived `shipments.status` only advances by `ShipmentStatusRank`. Stale events cannot reopen `CANCELLED`/`DELIVERED`. Missing timestamps do not affect rank (status rank + provider event id dedupe).
- **Booking:** Idempotency keys are shipment-scoped (`ship:{shipmentId}:…`). Failures persist via `ShippingBookingTx`. Rebook allowed from `FAILED`/`CANCELLED` (not after `DELIVERED`). Labels are idempotent per `booking_version`; a new successful book increments the version and supersedes prior labels for generation.

### APIs

| Method | Path | Access |
| --- | --- | --- |
| GET/POST/PUT | `/api/courier-configurations` | GET authenticated; writes OWNER |
| PATCH | `/api/courier-configurations/{id}/deactivate` | OWNER |
| GET | `/api/shipments/{id}/shipping` | Authenticated |
| POST | `/api/shipments/{id}/book` | Authenticated |
| POST | `/api/shipments/{id}/book-manual` | Authenticated |
| POST | `/api/shipments/{id}/cancel-booking` | Authenticated |
| POST/GET | `/api/shipments/{id}/labels` | Authenticated |
| GET | `/api/shipping-labels/{id}/download` | Authenticated |
| GET/POST | `/api/shipments/{id}/tracking` | Authenticated |
| POST | `/api/shipments/{id}/tracking/sync` | Authenticated |
| POST | `/api/shipping/webhooks/mock` | Authenticated (foundation; signed public webhooks later) |

### Deployment requirements

- Set a strong `KAINAZI_SECRETS_KEY` outside local development.
- Persist `KAINAZI_SHIPPING_STORAGE` (or equivalent) across restarts if labels must survive redeploys.
- Do not log decrypted credentials or accept arbitrary provider base URLs from ordinary users.

## Returns and RTO

The `returns` package owns customer returns and Return to Origin. It reads order and shipment eligibility through `OrderService` / `FulfillmentService` and restocks only through `InventoryService.restock`.

### Eligibility

- Only dispatched quantities may be returned.
- Cumulative requested quantities on non-REJECTED / non-CANCELLED returns cannot exceed dispatched quantity per order item.
- Multiple **customer** returns against one order are allowed within that cap.
- Partially dispatched orders may only return already-dispatched units.
- **RTO** is shipment-scoped: one RTO per shipment (`uk_returns_rto_shipment`). Rejected for `DELIVERED` or `CANCELLED` shipment logistics status (409).

### Lifecycle

Customer return: `REQUESTED → APPROVED → IN_TRANSIT → RECEIVED → INSPECTING → COMPLETED` (reject/cancel at early stages).

RTO starts at `IN_TRANSIT` (no customer approval), then `RECEIVED → INSPECTING → COMPLETED`.

### Concurrency and quantity accounting (Assignment I / V17)

- Mutating return APIs lock the return row with tenant-scoped `SELECT … FOR UPDATE` plus `@Version` on `returns`.
- Duplicate receive is rejected (status must be `IN_TRANSIT`; item already received → 409).
- Completion requires every item fully accounted: `accepted + rejected == received`, and for `RESTOCK` disposition `restocked == accepted`.
- **Reinspection policy (immutability):** after a return item has been restocked, disposition and accepted/rejected quantities cannot change. Compensating stock uses `InventoryService.writeOff` (or a new restock with a new reference); historical movements are never rewritten or deleted.
- Concurrent completion: exactly one succeeds; the other gets 409.

### Receiving and inspection

- Receive records actual quantities and receiving warehouse (short receipts allowed).
- Inspection sets accepted/rejected, disposition, and optional restock quantity.
- Rules: accepted + rejected ≤ received (DB check); restock ≤ accepted; only `RESTOCK` may increase sellable stock.
- Duplicate restock on the same return item is rejected (409).

### Inventory restoration

- `RESTOCK` calls `InventoryService.restock` with `CUSTOMER_RETURN` or `RTO_RESTOCK` and reference id = `{returnId}:{returnItemId}` (idempotent).
- Archived SKUs may still be restocked / written off; they remain non-orderable (`requireActiveSku` blocks reservations and new stock-in).
- `DAMAGED`, `DEFECTIVE`, `MISSING_PARTS`, `DISPOSE`, and `QUARANTINE` do not increase sellable on-hand stock.
- Quarantine is recorded as a disposition only; there is no separate quarantine balance ledger yet.
- `POST /api/inventory/write-off` permanently reduces sellable on-hand (`WRITE_OFF`); idempotent by reference id.

### Quantity precision

- Inventory and return quantities are **integer units only** (no fractional stock).
- Single-mutation maximum: `1_000_000_000`. Overflow of on-hand arithmetic returns 409 (not 500).
- Manual `STOCK_IN` / `STOCK_OUT` / adjustments are **not** globally unique by reference (repeated legitimate receipts allowed). Restock/write-off use DB idempotency keys.

### APIs

| Method | Path |
| --- | --- |
| GET | `/api/returns` |
| POST | `/api/orders/{orderId}/returns` |
| POST | `/api/shipments/{shipmentId}/rto` |
| GET | `/api/orders/{orderId}/return-eligibility` |
| GET | `/api/returns/{id}` |
| GET | `/api/returns/{id}/history` |
| POST | `/api/returns/{id}/approve` |
| POST | `/api/returns/{id}/mark-in-transit` |
| POST | `/api/returns/{id}/reject` |
| POST | `/api/returns/{id}/cancel` |
| POST | `/api/returns/{id}/receive` |
| POST | `/api/returns/{id}/inspect` |
| POST | `/api/returns/{id}/complete` |

### Known limitations

- No courier pickup, external return labels, marketplace return APIs, or refunds.
- Quarantine / damaged stock is not tracked as a separate inventory balance.

## Order operations

Package `orderops` adds seller operational surfaces on top of `order` / `fulfillment` / `inventory`: enriched filters, bulk preview/actions, warehouse fulfillment batches, consolidated picklists, exception queue, and activity timeline. Detail: [docs/modules/order-operations.md](docs/modules/order-operations.md). Frontend routes: `/orders`, `/order-ops/batches`, `/order-ops/exceptions`.

**Intended vs enforced boundaries:** packages are organizational. There is no ArchUnit (or similar) guard. Known cross-package repository use remains (Opus P2-5): `orderops` → order/fulfillment repositories; `shipping` → `fulfillment.ShipmentRepository`; `marketplace` → inventory/channel repositories and shipping crypto/storage. Do not claim boundaries are mechanically enforced.

## Single-instance and MOCK restrictions

Documented in [docs/operations.md](docs/operations.md). In short:

- **Single-instance assumptions:** in-memory login throttle, per-JVM Myntra rate limit / token manager, and local file label/workbook storage. Sync leases, Tag Loop job locks, and inventory row locks are DB-based and multi-node safe for those paths only.
- **MOCK marketplace:** `kainazi.marketplace.mock.enabled` defaults false; enabled in `local`/`test`. `ProductionSafetyValidator` refuses `prod` with MOCK enabled.
- Audit tracking for the deploy constraint: Opus P2-11 (`DEFERRED`).

## Testing

- Backend unit and integration tests cover inventory consume/restock/write-off, fulfillment (including second-wave outstanding quantity, short-pick release, fulfillment cancel, and package-reference helpers), returns integrity, shipping, marketplace foundation, marketplace/shipping reliability, Myntra PPMP V4 (Mockify-contract HTTP mocks / local test server), Tag Loop workbook flows, seller-day workflow validation, role authorization, concurrency/lock-order verification, timeline integrity, and order operations on Testcontainers MySQL through **V21**.
- Shared request helpers live in `com.kainazi.one.web` (`PageRequests`, `TextInputs`, `ReferenceNumbers`, `PageSorts`). Reference numbers keep the `PREFIX-<time36>-<rand36>` format with `SecureRandom` and DB uniqueness as the final guard.
- Auth tests cover concurrent refresh rotation, cookie Secure attributes, login throttling, and Angular shared refresh coordination.
- Order/fulfillment lifecycle tests cover concurrent confirm/cancel, warehouse reassignment guards, cancel-with-open-fulfillment, and concurrent dispatch.
- Tag Loop integrity tests cover completed-job immutability, concurrent complete, assignment conflicts, failed-reupload gating, corrected-source reimport, start/override precedence, and workbook versioning.
- Tag Loop Angular tests cover persist-before-generate, start/override precedence, lifecycle action gating, failed-reupload completion block, Pack Log ID string safety, and shared `parseApiError` handling.
- Frontend Vitest tests cover shared shell/primitives, order ops, fulfillment, returns, shipping, marketplace ops, Myntra console, and Tag Loops (JSDOM; not a real-browser or seller walkthrough).
- Docker must be running for the backend integration tests.
- Automated green ≠ seller acceptance. See [docs/seller-workflow-validation.md](docs/seller-workflow-validation.md).

## Not in this application yet

Verified Myntra production partner URLs/callback schemas, Amazon/Flipkart adapters, product publication, automated stock sync jobs, production courier APIs (Shiprocket/Delhivery/etc.), and refunds are not implemented. Mockify/staging/MOCK success is not production approval. Tag Loops prepares and validates the workbook; sellers still upload the finished file in the Myntra portal. Finding statuses: [docs/audit-closure-register.md](docs/audit-closure-register.md).
