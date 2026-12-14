# Kainazi One — Product Guide

> Learning guide for owners and operators. Describes the product **as implemented** at the post–Assignment AD stability gate (`PASS_WITH_DOCUMENTED_LIMITATIONS`).  
> Application revision under AC evidence: `ad973a0`. This guide is documentation only — not seller acceptance and not production Myntra/courier proof.

**Related:** [ARCHITECTURE.md](../ARCHITECTURE.md) · [authorization-matrix.md](authorization-matrix.md) · [stability-gate-decision.md](stability-gate-decision.md) · [integrations/myntra-ppmp-v4.md](integrations/myntra-ppmp-v4.md) · [modules/order-operations.md](modules/order-operations.md) · [operations.md](operations.md)

---

## 1. Product overview

### What it is

**Kainazi One** is a seller-facing **Order Management System (OMS)** delivered as a modular monolith: a Spring Boot API, an Angular SPA, and MySQL 8.4. One deployment serves one seller **tenant** at a time per login; data is isolated by tenant id on every business query.

### Problem it solves

A marketplace seller needs one place to:

1. Hold catalog, warehouses, and stock truth.
2. Take **manual** and **marketplace** orders into a unified order model.
3. Confirm stock, pick/pack/dispatch, book shipping (MANUAL/MOCK today), and handle returns/RTO.
4. Run marketplace ops (especially Myntra PPMP on Mockify / staging contracts) and Tag Loop workbook assistance.
5. See operational queues, batches, exceptions, and an order activity timeline.

It does **not** replace the marketplace seller portal for every action (for example Tag Loop portal upload remains manual).

### Who uses it

| Actor | Role |
|---|---|
| Company founder / admin | Registers → becomes **OWNER** |
| Warehouse / ops staff | Invited as **MEMBER** |
| Systems | Myntra callbacks (API key, not JWT); MOCK courier webhook |

No seeded demo accounts. No separate “approver” role.

### What OWNER can do (beyond MEMBER)

- Channel create/update/status; marketplace & Myntra **credentials** / tokens / raw callback view.
- Courier configuration create/update/deactivate.
- Invite / deactivate members; deactivate tenant.
- Everything MEMBER can do for daily ops.

### What MEMBER can do

Day-to-day catalog, warehouses, inventory, orders, fulfillment, shipping booking/labels/tracking (using configured couriers), returns/RTO, batches, exceptions, Tag Loops, non-credential marketplace/Myntra operations. Cannot manage credentials, courier configs, or membership.

### Tenant structure

- One **tenant** = one seller company.
- Many **users** (OWNER + MEMBERs) share that tenant.
- Many **channel connections** (e.g. several Myntra accounts) under the tenant.
- Catalog, warehouses, inventory, orders, fulfillments, shipments, returns, batches, exceptions are all **tenant-scoped**.

### Channel connection

A **channel connection** is a named link to a marketplace account type (`MYNTRA`, `AMAZON`, `FLIPKART`, `MOCK`) with status, auth metadata, and (OWNER-managed) encrypted credentials. Orders imported from a marketplace carry that connection id. Multiple connections = multiple marketplace accounts.

### Capability layers (do not confuse)

| Layer | Meaning | Examples |
|---|---|---|
| **1. Implemented & supported** | Usable in normal single-instance operation with automated regression | Manual orders, inventory, fulfillment, MANUAL/MOCK shipping, MOCK ingest, returns/RTO, batches, Tag Loop local workflow |
| **2. Implemented with limitations** | Code exists; incomplete UX, thin verification, or intentional unlinked steps | Myntra accept/reject linked; RTD/`cancelItems` HTTP without internal order mutation; exception coverage partial; reserve-under-order-id gap |
| **3. External / unproven** | Needs partner, credentials, or live network | Production Myntra, live couriers, verified callback schemas applied as mutations |
| **4. Planned / not implemented** | Roadmap only | Amazon/Flipkart real adapters, refunds, multi-replica redesign, automated portal Tag Loop upload |

---

## 2. Architecture (practical)

```mermaid
flowchart LR
  SPA[Angular SPA :4200] -->|HTTP /api + Bearer JWT| API[Spring Boot :8081]
  API --> DB[(MySQL 8.4)]
  API --> FS[Local LabelStorage]
  MP[Myntra / Mock adapters] --> API
  CB[Myntra callbacks x-api-key] --> API
```

### Pieces

| Piece | Role |
|---|---|
| **Angular SPA** | Screens, forms, navigation; feature HTTP services; `authGuard` for login |
| **Spring Boot API** | Controllers → services → JPA; tenant from JWT; role checks |
| **MySQL** | Source of truth; schema via Flyway **V1–V21** |
| **Tenant isolation** | `JwtAuthenticationFilter` sets `TenantContext`; services query by tenant |
| **AuthZ** | `ROLE_OWNER` / `ROLE_MEMBER`; OWNER-only methods `@PreAuthorize` |
| **Channel connections** | Integration identity for marketplace adapters |
| **Shared web/crypto/storage** | Errors, paging, credential cipher, file storage |
| **Module boundaries** | Each package owns its aggregates; orderops must not invent a second order status enum |
| **Flyway** | Only schema path; `ddl-auto=validate` |
| **Adapters** | `MarketplaceAdapter` (MOCK, Myntra, Amazon/Flipkart stubs); `CourierProvider` (MANUAL, MOCK) |
| **File storage** | `LocalFileLabelStorage` under `kainazi.shipping.storage-dir` — labels, Myntra docs, Tag Loop xlsx |

### How a UI action becomes state

1. User action on a feature screen → feature `*.service.ts` HTTP call with Bearer token.
2. `JwtAuthenticationFilter` validates JWT, loads ACTIVE user+tenant, sets `TenantContext`.
3. Controller validates DTO / role → domain `*Service` `@Transactional` method.
4. Service applies rules (locks, status machines) → repositories → MySQL.
5. Side effects: inventory movements, activity events (`OrderActivityService` with idempotency key), sync/inbound rows, or files via `LabelStorage`.
6. Errors → `ApiException` → structured API error; SPA shows field/banner errors (not false success when refresh fails — AB pattern).

---

## 3. Users and permissions

See [authorization-matrix.md](authorization-matrix.md) for the authoritative endpoint list.

**Registration:** `POST /api/auth/register` creates tenant + first OWNER.  
**Login / refresh / logout:** access JWT + HttpOnly refresh cookie; refresh family reuse detection; login throttle (in-memory, per email hash — single-instance assumption).  
**Session restore:** SPA refresh cookie → `/api/auth/refresh` → `/api/me`.

Frontend does **not** use route-level role guards; OWNER screens redirect MEMBERs in-component. Backend enforces OWNER-only APIs.

---

## 4. Modules

### 4.1 Identity and tenant

| Topic | Behavior |
|---|---|
| Register | Company + owner display name, email, password (8–72 UTF-8 bytes) |
| Login / logout | JWT + refresh cookie; logout revokes refresh |
| Refresh lifecycle | Rotating refresh; family reuse → revoke family |
| Roles | OWNER, MEMBER; `AccountStatus` ACTIVE/INACTIVE |
| Isolation | Every business row keyed by `tenant_id` |
| Lifecycle | OWNER deactivates members/tenant; inactive cannot authenticate |

**Why it exists:** Multi-user seller company without shared credentials across tenants.

### 4.2 Channel management

- Types: `MYNTRA`, `AMAZON`, `FLIPKART`, `MOCK`.
- Status: `PENDING` → `ACTIVE` / `INACTIVE` / `ERROR` (admin patch ACTIVE/INACTIVE).
- Auth/sync health metadata on the connection; credentials encrypted separately (OWNER).
- Orders and mappings point at a connection; multiple connections = multiple accounts.

**Amazon/Flipkart:** connection records and stubs exist; real partner adapters are **not** implemented as production integrations.

### 4.3 Product and SKU

- **Product** groups **SKUs** (`CatalogStatus` ACTIVE/ARCHIVED).
- **Channel SKU mapping** links SKU ↔ external marketplace id on a connection (`MappingStatus`).
- Active SKU required for inventory and order lines; archive soft-excludes from new work.
- Resolve helpers map external ids → internal SKU for ingest.

### 4.4 Warehouse

- Warehouses with codes; `ACTIVE` / `INACTIVE`.
- Channel warehouse mappings for marketplace warehouse codes.
- **Deactivate** refused if open fulfillment work or any on-hand/reserved stock remain.
- Inactive warehouses reject new stock ops and allocations.

### 4.5 Inventory

**Quantities (per SKU × warehouse balance):**

| Term | Meaning |
|---|---|
| **On-hand** | Physical units recorded in the system |
| **Reserved** | Units held for order (or other) references |
| **Available** | `onHand − reserved` |

**Example:** On-hand 100, reserved 30 → available 70. Confirm of 10 units → reserved 40, available 60; on-hand still 100 until dispatch consumes.

**Movements** (`InventoryMovementType`): opening/in/out/adjustments, reservation/release, `ORDER_DEDUCTION`, return/RTO restock, write-off. Immutable history.

**Operations:** receive, issue, adjust, write-off; reserve / release; order confirm uses `reserve`; dispatch uses `consumeReservation` (reduces on-hand + reserved together — does not free available). Short-pick / fulfillment cancel releases unpicked reserved qty.

**Important limit:** Manual **release** of a reservation whose reference is an order UUID is **blocked** (409 — cancel the order instead). Manual **reserve** under an order UUID is **not** equivalently blocked (known gap P2-2): can strand confirm.

**Manual receipts** are intentionally repeatable (product decision F-52) unless an idempotency key path applies (write-off/returns).

### 4.6 Order management

| Concept | Detail |
|---|---|
| Manual order | `OrderSource.MANUAL` via `POST /api/orders` |
| Marketplace order | `CHANNEL` via import / ingest; needs ACTIVE connection + external id |
| Items | SKU, qty, warehouse assignment |
| Confirm | Locks order; reserves stock per (sku, warehouse); → `CONFIRMED` |
| Hold / reopen | `ON_HOLD` ↔ `NEW`; **confirm from hold is allowed** (product rule F-22) |
| Cancel | Cancels open fulfillment; releases ACTIVE reservations if previously confirmed/processing/partial |
| Bulk | Preview then action; max 50; confirm/hold/release/processing/cancel/assign warehouse/add to batch/export |
| History | Status history + order-ops timeline |

**Statuses:** `NEW` → `ON_HOLD` ↔ `NEW` → `CONFIRMED` → `PROCESSING` → `PARTIALLY_FULFILLED` → `FULFILLED`, plus `CANCELLED` from eligible states (`OrderStatusTransitions`).

### 4.7 Fulfillment

- Create wave against confirmed/processing/partial order: `POST /api/orders/{id}/fulfillments`.
- Multiple waves allowed for residual quantities (short-pick remainder).
- **Pick tasks:** pick qty → complete (SHORT if under requested); shortfall releases reservation and clamps line (V19 allows zero remaining).
- **Packages:** create → add items → pack → dispatch.
- Dispatch creates/updates **Shipment** and **consumes** reservations for dispatched qty.
- Cancel fulfillment (non-dispatched) releases undispicked reservation **without** cancelling the sales order.

**Statuses:** `CREATED` → `PICKING` → `PICKED` → `PACKING` → `PACKED` → `DISPATCHED` / `CANCELLED`.

### 4.8 Shipping

- Shipments originate from fulfillment dispatch.
- **Courier configurations** (OWNER): MANUAL or MOCK, TEST/PRODUCTION env metadata.
- Book / book-manual / cancel booking / generate & download label / sync or manual tracking.
- Tracking status advances by rank (`ShipmentStatusRank`); DELIVERED/CANCELLED are terminal.
- Live courier networks are **not** integrated — success with MOCK ≠ live acceptance.

### 4.9 Marketplace

```mermaid
flowchart TB
  Conn[ChannelConnection] --> Cred[Encrypted credentials OWNER]
  Conn --> Adapter[MarketplaceAdapter]
  Adapter --> Mock[MOCK adapter]
  Adapter --> Myntra[Myntra PPMP adapter]
  Adapter --> Stubs[Amazon/Flipkart stubs]
  Sync[MarketplaceSyncOperation] --> Adapter
  Inbound[InboundEvent] --> Classify[Auth + dedupe + IGNORED if schema unknown]
```

| Capability | Status |
|---|---|
| MOCK seed / import / events | Supported for seller-day automation |
| Myntra Mockify-compatible ops | Implemented for verified local/Mockify contracts |
| Inventory push / order retrieve / accept/reject | Implemented; accept/reject linked to internal order where designed |
| RTD / cancelItems / dispatch linkage | HTTP may succeed; **internal order not fully linked** (intentional without verified mapping) |
| Callbacks | Auth + body digest dedupe; unsupported schema → `IGNORED`, **no business mutation** |
| Production Myntra | External dependency — not proven |

### 4.10 Returns and RTO

| Type | Entry |
|---|---|
| Customer return | From order; approve → transit → receive → inspect → complete |
| RTO | From shipment; blocked if shipment DELIVERED/CANCELLED; one active RTO per shipment |

Inspection dispositions (`RESTOCK`, `DAMAGED`, …). Complete requires all items inspected; restock only for RESTOCK disposition → inventory restock movement.

### 4.11 Order operations

- **Work queues:** counts + deep links (`GET /api/order-ops/work-queues`) for Home.
- **Batches:** OPEN → add orders (same warehouse) → start PROCESSING → complete/cancel; consolidated picklist JSON/HTML.
- **Exceptions:** typed open/resolved rows; resolve requires operator note on UI.
- **Timeline:** idempotent activity events (V21 `idempotency_key` NOT NULL, unique per tenant).

### 4.12 Tag Loop

Local assistant for Myntra bulk tag assignment workbooks:

1. Create job on a Myntra connection.
2. Upload Pack Log / source workbook.
3. Upload or select official template.
4. Reconcile → assign sequence (seller edits).
5. Generate workbook → download.
6. Re-upload validate → complete.

**Boundary:** Portal upload of the finished workbook is a **manual seller action** outside Kainazi One. Max upload 5 MB. Files in LabelStorage (`tagloop-*.xlsx`).

---

## 5. Business concepts glossary

| Concept | Meaning | Why | Owns | Depends |
|---|---|---|---|---|
| **Tenant** | Seller company boundary | Isolate data | identity | everything |
| **Channel connection** | Marketplace account link | Multi-account integrations | channel | order, marketplace, mappings |
| **Marketplace order** | `OrderSource.CHANNEL` | Ingest external demand | order + marketplace | channel, inventory on confirm |
| **Manual order** | Seller-entered order | Offline / phone / non-API | order | catalog, warehouse |
| **Product / SKU** | Sellable unit hierarchy | Catalog truth | product | inventory, orders |
| **Warehouse** | Stock/fulfillment location | Multi-location ops | warehouse | inventory, fulfillment |
| **On-hand / reserved / available** | Stock math | Prevent oversell | inventory | order confirm, dispatch |
| **Reservation** | Hold against a reference (usually order id) | Soft allocate | inventory | order, fulfillment |
| **Fulfillment** | One pick/pack/dispatch wave | Partial & multi-wave | fulfillment | order, inventory |
| **Fulfillment wave** | Another fulfillment on same order | Short-pick remainder | fulfillment | order |
| **Pick task** | Line-level pick work | Warehouse execution | fulfillment | inventory release on short |
| **Package** | Packed carton before dispatch | Physical grouping | fulfillment | shipping |
| **Shipment** | Dispatched package logistics record | Tracking/booking | fulfillment + shipping | courier |
| **AWB / tracking** | Carrier reference | Trace parcel | shipping | UI, returns/RTO |
| **RTD** | Myntra Ready To Dispatch | Marketplace ship gate | marketplace.myntra | packets; limited order link |
| **RTO** | Return to origin from shipment | Failed delivery stock | returns | shipping, inventory |
| **Customer return** | Buyer-initiated return | Post-delivery reverse | returns | order, inventory |
| **Return disposition** | Inspect outcome | Restock vs scrap | returns | inventory |
| **Stock movement** | Immutable qty ledger row | Audit trail | inventory | reports/UI |
| **Order batch** | Group of orders for one warehouse pick | Floor efficiency | orderops | order, fulfillment |
| **Exception** | Operational problem flag | Queue work | orderops | marketplace/order |
| **Inbound event** | Captured marketplace webhook/payload | Investigation + future apply | marketplace | connection |
| **Sync operation** | Outbound/inbound job record | Retry/observability | marketplace | adapters |
| **Idempotency** | Safe retries (activity keys, sync, movements) | No duplicate side effects | web + domains | clients |
| **Tag Loop** | Workbook assign/generate/validate job | Bulk tag ops assist | marketplace.myntra.tagloops | connection, storage |
| **Pack Log** | Source export of pack/order lines for Tag Loop | Input to reconciliation | Tag Loop IO | seller portal export |

---

## 6. Frontend navigation

Shell groups (all authenticated users see the same nav; OWNER-only actions gated on screen):

| Nav | Routes |
|---|---|
| Home | `/home` |
| Work | `/orders`, `/order-ops/batches`, `/order-ops/exceptions`, `/fulfillment` |
| Catalog | `/products`, `/warehouses`, `/inventory` |
| Network | `/channels`, `/marketplace`, `/shipping`, `/returns` |

Auth: `/login`, `/register` (unguarded). Catch-all → `/home`.

### Screen guide (summary)

| Screen | Purpose | Who | Reads | Important writes | After success / failure |
|---|---|---|---|---|---|
| **Home** | Work queues + invite | All; invite OWNER | `/order-ops/work-queues`, `/me` | `POST /api/users` | Queues refresh; invite clears form / shows API error |
| **Products list/detail/SKU** | Catalog & mappings | All | products/skus/mappings | create/update/archive/mapping | List/detail refresh; archive soft-hides |
| **Warehouses** | Locations & mappings | All | warehouses/mappings | create/update/status/mappings | Deactivate fails if stock/open work |
| **Inventory list** | Balances | All | balances | — | Stale rows cleared on filter failure |
| **Receive/Issue/Adjust** | Stock moves | All | SKU/WH lookup | receive/issue/adjust | Confirm dialog; movements appear |
| **Reservations** | Manual reserve/release | All | — | reserve/release | Order-ref release → 409 |
| **Movements** | History | All | movements | — | Paged filters |
| **Orders list** | Queue + bulk | All | orders, channels, WH | bulk-preview/action | Preview must succeed before execute |
| **Order new** | Manual create | All | SKU/WH/channel | `POST /orders` | → detail |
| **Order detail** | Lifecycle | All | order, history, ops | confirm/hold/reopen/cancel | Success kept if timeline refresh fails (`refreshWarning`) |
| **Batches** | Pick grouping | All | batches | create/add/start/complete/picklist | Complete needs processing rules |
| **Exceptions** | Resolve ops issues | All | exceptions | resolve (+ note) | Note required |
| **Fulfillment list/detail** | Pick→pack→dispatch | All | fulfillments | pick/complete/pack/dispatch | Qty persisted before complete |
| **Shipping list/detail** | Book/label/track | All | shipments | book/label/tracking | MOCK/MANUAL only |
| **Courier configs** | Carrier setup | **OWNER** | configs | CRUD/deactivate | MEMBER redirected |
| **Returns list/create/detail** | Returns & RTO | All | returns, eligibility | lifecycle posts | Status-gated buttons |
| **Channels** | Connection admin | List all; edit OWNER | channels | create/status/creds | Credentials OWNER |
| **Marketplace ops** | Sync/events | All | sync, events | replay | Replay rules apply |
| **Myntra console** | PPMP ops | Creds OWNER | connection, sync | inventory/orders/RTD/packets | Mockify ≠ production |
| **Tag Loop** | Workbook job | All | jobs | upload/assign/generate/… | Portal upload still manual |

---

## 7. End-to-end workflows

For each flow: **start → UI → API/service → data → statuses → inventory → activity → failures**.

### 7.1 Tenant → warehouse → catalog

1. **Start:** empty DB / new company.  
2. **UI:** `/register` → `/home` → create warehouses (`/warehouses/new`) → products/SKUs (`/products`).  
3. **API:** `AuthController.register` → `WarehouseService.create` → `ProductService` create product/SKU.  
4. **DB:** `tenants`, `users`, `warehouses`, `products`, `skus`.  
5. **Fail:** validation errors; duplicate codes → 409.

### 7.2 Opening stock receipt

1. **Start:** ACTIVE SKU + ACTIVE warehouse.  
2. **UI:** `/inventory/receive`.  
3. **API:** `POST /api/inventory/receive` → `InventoryService.receive`.  
4. **DB:** `inventory_balances` on-hand ↑; `inventory_movements` (`OPENING_STOCK`/`STOCK_IN`).  
5. **Fail:** inactive SKU/WH; over max qty.

### 7.3 Manual order create + confirm

1. **Start:** stock available.  
2. **UI:** `/orders/new` → detail → Confirm.  
3. **API:** `OrderService.create` → `confirm` → `InventoryService.reserve` (reference = order id).  
4. **DB:** `orders`/`order_items` `NEW`→`CONFIRMED`; reservation ACTIVE; movement RESERVATION; activity events.  
5. **Fail:** insufficient available; existing ACTIVE reservation on that order ref; bad transition.

### 7.4 Marketplace order via MOCK

1. **Start:** ACTIVE MOCK connection (+ mappings as needed).  
2. **UI:** Marketplace ops / channel detail import or mock seed.  
3. **API:** `MarketplaceOrderIngestionService.importOrder` / ingest → `OrderService.createChannelImport`.  
4. **DB:** CHANNEL order `NEW` — **no auto-reserve** until confirm.  
5. **Fail:** inactive connection; duplicate external id → exception types possible.

### 7.5 Hold and release

1. **UI:** Order detail Hold / Reopen.  
2. **API:** `hold` / `releaseHold` (`ON_HOLD`↔`NEW`). Confirm from `ON_HOLD` also allowed.  
3. **Inventory:** hold alone does not reserve; confirm from hold reserves.

### 7.6 Multi-warehouse fulfillment

1. **Start:** lines with different warehouses or sequential waves.  
2. **UI:** Create fulfillment per wave; pick/pack/dispatch per warehouse wave.  
3. **API:** `FulfillmentService.create` … `dispatch`.  
4. **Order status:** first wave moves toward PROCESSING; partial dispatch → `PARTIALLY_FULFILLED`.

### 7.7 Picking and short-picking

1. **UI:** Fulfillment detail — enter pick qty → Complete.  
2. **API:** `pick` then `completePick`; shortfall → `releaseQuantity` + clamp line.  
3. **Statuses:** pick task SHORT/COMPLETED; residual wave can fulfill remainder.

### 7.8 Packing and shipping

1. **UI:** Create package → add items → Pack → Dispatch → Shipping detail Book / Label.  
2. **API:** fulfillment pack/dispatch; `ShippingService.book` / `generateLabel`.  
3. **DB:** packages PACKED/DISPATCHED; shipment booking; label file + `shipment_labels` row; consume reservation → ORDER_DEDUCTION.  
4. **Fail:** book without active courier; provider MOCK/MANUAL errors surfaced on sync rows / API errors.

### 7.9 Tracking and delivery

1. **UI:** Sync tracking or add manual event.  
2. **API:** `syncTracking` / `addManualTracking`; MOCK webhook `POST /api/shipping/webhooks/mock`.  
3. **Rule:** status only advances by rank; cannot reopen DELIVERED via lower event.

### 7.10 Customer return + restock

1. **Start:** dispatched qty remaining returnable.  
2. **UI:** `/returns/new` → detail approve → receive → inspect (RESTOCK) → complete.  
3. **API:** `ReturnService` lifecycle → `InventoryService.restock`.  
4. **DB:** return statuses; movements `CUSTOMER_RETURN`.

### 7.11 RTO + restock

1. **Start:** non-delivered, non-cancelled shipment.  
2. **UI:** `/returns/rto` → receive/inspect/complete.  
3. **API:** `createRto` → same inspect/restock path; movement `RTO_RESTOCK`.  
4. **Fail:** second RTO for same shipment; delivered shipment.

### 7.12 Batch + picklist

1. **UI:** Create batch (warehouse) → add orders → Start → Print picklist → Complete.  
2. **API:** `FulfillmentBatchService`; `picklist` / `picklistHtml` (authenticated).  
3. **Rules:** OPEN for membership edits; complete needs processing + pick work finished.

### 7.13 Exception create + resolve

1. **Create:** often automatic from marketplace/fulfillment failure paths (`ensureOpenForSource`); manual create also available via API.  
2. **UI:** `/order-ops/exceptions` → Resolve with note.  
3. **API:** `OrderExceptionService.resolve`.  
4. **Limit:** not every failure type raises an exception (known partial F-35).

### 7.14 Myntra PPMP (verified limits)

1. **Start:** MYNTRA connection + OWNER credentials + Mockify/compatible env.  
2. **UI:** `/marketplace/myntra/:connectionId` — inventory update, order retrieve, accept/reject, packets/docs, RTD.  
3. **Verified:** local/Mockify-oriented adapter behavior + automated tests — **not** production partner approval.  
4. **Callbacks:** captured; unverified schema → IGNORED (no order mutation).  
5. **RTD/cancelItems:** may call partner API without full internal linkage.

### 7.15 Tag Loop generate + re-upload

1. **UI:** `/marketplace/myntra/:connectionId/tag-loops`.  
2. **API:** `TagLoopWorkflowService` status machine through `GENERATED` → `REUPLOAD_VALIDATED` → `COMPLETED`.  
3. **Files:** stored under tenant LabelStorage keys.  
4. **After complete:** seller still uploads workbook to Myntra portal manually.

---

## 8. Data ownership and module relationships

```mermaid
flowchart TB
  identity[identity] --> channel[channel]
  channel --> product[product mappings]
  channel --> warehouse[warehouse mappings]
  product --> inventory[inventory]
  warehouse --> inventory
  inventory --> order[order]
  channel --> order
  order --> fulfillment[fulfillment]
  inventory --> fulfillment
  fulfillment --> shipping[shipping]
  order --> returns[returns]
  shipping --> returns
  inventory --> returns
  order --> orderops[orderops]
  fulfillment --> orderops
  marketplace[marketplace] --> order
  marketplace --> channel
  tagloop[tagloops] --> marketplace
```

| Data | Owner module | Consumers |
|---|---|---|
| Users/tenant | identity | security |
| Connections | channel | marketplace, mappings, orders |
| SKU/product | product | inventory, order, marketplace |
| Warehouse | warehouse | inventory, fulfillment, batches |
| Balances/reservations | inventory | order, fulfillment, returns |
| Sales order | order | fulfillment, returns, orderops, marketplace links |
| Fulfillment/shipment rows | fulfillment | shipping, returns |
| Booking/labels/tracking | shipping | UI |
| Sync/inbound/Myntra | marketplace | orderops exceptions |
| Batches/exceptions/activity | orderops | Home, order UI |
| Tag Loop jobs/files | tagloops + storage | Myntra ops |

---

## 9. Supported statuses and important business rules

### Order

`NEW`, `ON_HOLD`, `CONFIRMED`, `PROCESSING`, `PARTIALLY_FULFILLED`, `FULFILLED`, `CANCELLED`  
- Confirm reserves; cancel releases unconsumed reservations after open fulfillment cancel.  
- `ON_HOLD` → `CONFIRMED` allowed.  
- Warehouse assign only on `NEW`/`ON_HOLD` without reservations/fulfillment work.

### Fulfillment / pick / package

See §4.7. Short-pick releases shortfall. Cannot cancel after dispatched qty.

### Inventory reservation

One ACTIVE reservation per (tenant, sku, warehouse, reference). Consume on dispatch ≠ release.

### Return

`REQUESTED` → `APPROVED` → `IN_TRANSIT` → `RECEIVED` → `INSPECTING` → `COMPLETED` (+ reject/cancel paths). Qty ≤ remaining returnable.

### Batch

`OPEN` → `PROCESSING` → `COMPLETED` / `CANCELLED`.

### Tag Loop job

`CREATED` → … → `COMPLETED` / `FAILED` (see §4.12).

### Shipping booking / tracking

Booking: `NOT_BOOKED` → `PENDING`/`BOOKED`/`FAILED`/`CANCELLED`. Tracking monotonic by rank.

---

## 10. External integration boundaries

| Integration | Boundary |
|---|---|
| **Myntra production** | Credentials, seller permissions, rate limits, base URL — external |
| **Callback schemas / signatures** | Unverified → store & IGNORED; do not invent HMAC/business apply |
| **Assignment Update** | Unsupported |
| **RTD / cancelItems linkage** | Partner HTTP ≠ full OMS mutation |
| **Amazon / Flipkart** | Stubs / connection types only |
| **Live couriers** | Not implemented; MANUAL/MOCK only |
| **Tag Loop portal upload** | Manual outside the app |
| **Invoices** | Myntra packet documents only where fetched; not a general invoicing module |

---

## 11. Known limitations

Aligned with [stability-gate-decision.md](stability-gate-decision.md):

- Single-instance assumptions (in-memory login throttle, per-JVM Myntra token/rate limits).
- Local filesystem for labels and Tag Loop workbooks (volume required).
- Incomplete browser accessibility / narrow-screen verification (A-20/A-21).
- Inventory manual `reserve` under order UUID can block confirm (P2-2 remainder).
- Exceptions not raised for every failure class (F-35).
- Tag Loop `EXCLUDED`/`FAILED` row/job paths largely unused (F-57).
- No real seller acceptance sign-off yet.
- Query/reporting dashboards beyond work queues are minimal.
- Search/UX polish incomplete on some forms (A-08).

---

## 12. Suggested reading order (deeper)

1. This guide (§1–3, §5, §7).  
2. [ARCHITECTURE.md](../ARCHITECTURE.md) — packages, schema V1–V21, limits.  
3. [authorization-matrix.md](authorization-matrix.md).  
4. [modules/order-operations.md](modules/order-operations.md).  
5. [integrations/myntra-ppmp-v4.md](integrations/myntra-ppmp-v4.md).  
6. [operations.md](operations.md) — deploy, backups, single-instance.  
7. [seller-workflow-validation.md](seller-workflow-validation.md) — automated seller-day + blank human checklist.  
8. [stability-verification.md](stability-verification.md) + [stability-gate-decision.md](stability-gate-decision.md).  
9. Code entry points: `OrderService`, `InventoryService`, `FulfillmentService`, `MyntraOperationsService`, `TagLoopWorkflowService`, `frontend/src/app/app.routes.ts`.

---

## Document control

| Item | Value |
|---|---|
| Assignment | AE — Product and Workflow Discovery |
| Nature | Documentation / learning only |
| Application code changed | **None** |
| Unverified claims | Production partner behavior; live courier; full WCAG; seller acceptance — explicitly out of scope |
