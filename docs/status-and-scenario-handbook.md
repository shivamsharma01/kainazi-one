# Kainazi One — Status and Scenario Handbook

> Operational reference for statuses, transitions, inventory effects, failures, and retries.  
> Complements [docs/product-guide.md](product-guide.md) (what the product is / screens). This handbook answers **what each status means and what happens when something moves**.

**Documented revision:** `b59dfda` (Assignment AE committed; application code under AC evidence `ad973a0`).  
**Stability context:** [stability-gate-decision.md](stability-gate-decision.md) — `PASS_WITH_DOCUMENTED_LIMITATIONS`.  
**Auth:** [authorization-matrix.md](authorization-matrix.md).

---

## 1. How to read this handbook

| Notation | Meaning |
|---|---|
| **Allowed** | Transition accepted by the status machine / service when preconditions hold |
| **Rejected** | Explicit 4xx (usually 409/400) before or instead of mutation |
| **Conditional** | Allowed only when extra business checks pass |
| **Derived** | Status computed from related records (e.g. order progress from dispatched totals) |
| **Schema-only / unused** | Enum or method exists but normal APIs do not reach it |
| **Verified vs Mockify** | Partner HTTP may succeed in tests; production Myntra/courier is **not** claimed |

Each major section ends with a **source index** (classes / key tests). Prefer those over older audit narratives when they disagree.

---

## 2. Status vocabulary and transition notation

Tables use:

| Current status | Action/event | Preconditions | Next status | Inventory effect | Related record effects | Failure behavior |

Inventory shorthand: **OH** = on-hand, **R** = reserved, **A** = available = `OH − R` (`InventoryBalance.getAvailableQuantity()`).

Typical request path: SPA → controller → `*Service` (`@Transactional`) → JPA → MySQL; files via `LabelStorage`.

---

## 3. Order status machine

**Enum:** `OrderStatus` — `NEW`, `ON_HOLD`, `CONFIRMED`, `PROCESSING`, `PARTIALLY_FULFILLED`, `FULFILLED`, `CANCELLED`  
**Rules:** `OrderStatusTransitions` · **Service:** `OrderService`

### 3.1 Business meaning

| Status | Meaning |
|---|---|
| `NEW` | Created (manual or channel import); no stock reservation yet |
| `ON_HOLD` | Parked; no reservation change from hold itself |
| `CONFIRMED` | Accepted; stock **reserved** per line `(sku, warehouse)` with reference = order UUID string |
| `PROCESSING` | Fulfillment work has started (first wave or progress sync) |
| `PARTIALLY_FULFILLED` | Some but not all ordered qty dispatched |
| `FULFILLED` | All ordered qty dispatched (terminal for progress) |
| `CANCELLED` | Terminal; open fulfillments cancelled first when possible |

### 3.2 Allowed transitions

```mermaid
stateDiagram-v2
  [*] --> NEW
  NEW --> ON_HOLD: hold
  NEW --> CONFIRMED: confirm
  NEW --> CANCELLED: cancel
  ON_HOLD --> NEW: reopen / releaseHold
  ON_HOLD --> CONFIRMED: confirm
  ON_HOLD --> CANCELLED: cancel
  CONFIRMED --> PROCESSING: markProcessing / first fulfillment / sync
  CONFIRMED --> CANCELLED: cancel
  PROCESSING --> PARTIALLY_FULFILLED: partial dispatch
  PROCESSING --> FULFILLED: full dispatch
  PROCESSING --> CANCELLED: cancel
  PARTIALLY_FULFILLED --> FULFILLED: remaining dispatch
  PARTIALLY_FULFILLED --> PARTIALLY_FULFILLED: further partial sync
  PARTIALLY_FULFILLED --> CANCELLED: cancel
```

| Current | Action/event | Preconditions | Next | Inventory | Related | Failure |
|---|---|---|---|---|---|---|
| `NEW` | `confirm` | No ACTIVE reservation already for order ref; stock available | `CONFIRMED` | `reserve` per aggregated lines | Status history; activity | 409 insufficient / already reserved / bad transition |
| `NEW` | `hold` | — | `ON_HOLD` | none | history | 409 if not from NEW |
| `ON_HOLD` | `releaseHold` / reopen | — | `NEW` | none | history | 409 if not ON_HOLD |
| `ON_HOLD` | `confirm` | Same as confirm from NEW | `CONFIRMED` | `reserve` | history | same as confirm |
| `CONFIRMED` | `markProcessing` | Status **exactly** `CONFIRMED` | `PROCESSING` | none | history | No-op/reject if already past CONFIRMED |
| `CONFIRMED` / `PROCESSING` / `PARTIALLY_FULFILLED` | First/later fulfillment create + dispatch sync | `canCreateFulfillment` | `PROCESSING` / `PARTIALLY_FULFILLED` / `FULFILLED` | see fulfillment | fulfillment rows | qty / stock errors |
| eligible | `cancel` | Transition allowed; reason required | `CANCELLED` | If prev ∈ {CONFIRMED, PROCESSING, PARTIALLY_FULFILLED}: `releaseAllForReference` after open FF cancel | Cancel open FFs; history | 409 if FF has dispatched qty; transition illegal |

**Special rule:** `ON_HOLD` → `CONFIRMED` is **allowed** (product rule F-22 / ARCHITECTURE). Hold does **not** reserve; confirm from hold **does**.

### 3.3 Rejected / terminal

| Case | Behavior |
|---|---|
| `FULFILLED` or `CANCELLED` → anything | 409 |
| Confirm when ACTIVE reservation already exists for order id | 409 (includes P2-2 stranded case) |
| Cancel when an open fulfillment already has `dispatchedQuantity > 0` | 409 — cancel those fulfillments first via fulfillment cancel where still allowed, or finish logistics path |
| Create fulfillment from `NEW` / `ON_HOLD` / `CANCELLED` / `FULFILLED` | Rejected (`canCreateFulfillment` / active checks) |

### 3.4 Partial fulfillment and waves

`OrderService.syncFulfillmentProgress(orderedQty, dispatchedQty)`:

- `dispatched == 0`: if `CONFIRMED` → `PROCESSING`, else keep.
- `0 < dispatched < ordered` → `PARTIALLY_FULFILLED` (self-transition allowed).
- `dispatched == ordered` → `FULFILLED`.
- Jumping from `CONFIRMED` may insert intermediate `PROCESSING` history.
- No-op if already `CANCELLED` / `FULFILLED`.

Multiple fulfillment waves: each `FulfillmentService.create` requests outstanding qty; short-pick clamps and releases; residual wave can fulfill remainder.

**Sources:** `order/OrderStatusTransitions.java`, `OrderService.java`, `OrderFulfillmentHooksImpl.java`  
**Tests:** `OrderStatusTransitionsTest`, `OrderFlowTest`, `OrderLifecycleConcurrencyFlowTest`

---

## 4. Inventory and reservation behavior

**Service:** `InventoryService` · **Balance:** `InventoryBalance`

### 4.1 Quantities

| Term | Definition |
|---|---|
| On-hand (OH) | Units physically recorded |
| Reserved (R) | Units held for references (usually order UUID) |
| Available (A) | `OH − R` |

`MAX_QUANTITY` = `1_000_000_000`. Quantity must be ≥ 1 and ≤ max (except where zero short-pick clamps lines).

### 4.2 Reserve vs release vs consume

| Operation | OH | R | A | Movement | Notes |
|---|---|---|---|---|---|
| **Reserve** | same | ↑ | ↓ | `RESERVATION` | One ACTIVE per (tenant, sku, warehouse, reference) |
| **Release** (full/partial) | same | ↓ | ↑ | `RESERVATION_RELEASE` | Returns hold to available |
| **Consume** (dispatch) | ↓ | ↓ | same | `ORDER_DEDUCTION` | Does **not** free available; stock left the building |

### 4.3 Movement types (when created)

| Type | Typical cause |
|---|---|
| `OPENING_STOCK` | First receive onto empty balance |
| `STOCK_IN` | Subsequent receive |
| `STOCK_OUT` | Issue |
| `ADJUSTMENT_IN` / `ADJUSTMENT_OUT` | Adjust |
| `RESERVATION` | Confirm / ensureReservedQuantity |
| `RESERVATION_RELEASE` | Cancel order, short-pick, FF cancel, manual release |
| `ORDER_DEDUCTION` | Package dispatch consume |
| `CUSTOMER_RETURN` / `RTO_RESTOCK` | Inspect RESTOCK |
| `WRITE_OFF` | Write-off |

**Idempotent by `(movementType, referenceId)`:** `restock`, `writeOff` — replay returns current balance without double apply.  
**Manual receipts:** intentionally **repeatable** (no idempotency key required) — product decision F-52.

### 4.4 Numerical example (matches implementation math)

Start balance for SKU×WH: **OH=100, R=0, A=100**.

| Step | Action | OH | R | A | Movement |
|---|---|---:|---:|---:|---|
| 1 | Confirm order for 10 units | 100 | 10 | 90 | `RESERVATION` +10 R |
| 2 | Short-pick: pick 6 of 10 → release shortfall 4 | 100 | 6 | 94 | `RESERVATION_RELEASE` −4 R; line clamped to 6 |
| 3 | Dispatch 6 | 94 | 0 | 94 | `ORDER_DEDUCTION` −6 OH and −6 R |

If instead after step 1 you dispatch 6 **without** short-picking the rest: OH=94, R=4, A=90 (4 still reserved for undispicked demand until released/cancelled/consumed).

### 4.5 Reservation ownership (P2-2)

| Path | Guard |
|---|---|
| Public `POST …/reservations/release` | If reference parses as UUID **and** an order exists → **409** (“release through order cancellation”) |
| `releaseAllForReference` / `releaseQuantity` (order/fulfillment internals) | No that assert — intentional |
| Public `reserve` | **No** equivalent “do not reserve under order id” guard — a MEMBER can pre-reserve under an order UUID and strand `confirm` |

### 4.6 Transition-style table (inventory ops)

| Current | Action | Preconditions | Next balance | Inventory | Related | Failure |
|---|---|---|---|---|---|---|
| Balance | `receive` | Active SKU+WH | OH↑ | OPENING_STOCK or STOCK_IN | — | 400/409 inactive |
| Balance | `issue` | OH−qty ≥ R | OH↓ | STOCK_OUT | — | 409 would breach reserved |
| Balance | `reserve` | A≥qty; no other ACTIVE same key | R↑ | RESERVATION | reservation ACTIVE | 409 insufficient / duplicate ACTIVE |
| ACTIVE reservation | manual `release` | Not order-owned UUID | R↓; RELEASED | RESERVATION_RELEASE | — | 409 order-owned |
| ACTIVE | `consumeReservation` | qty ≤ outstanding reserved | OH↓ R↓ | ORDER_DEDUCTION | CONSUMED when zero | 409 missing ACTIVE |
| Balance | `restock` / `writeOff` | Valid type/reason/ref | OH± | typed; idempotent | — | 409 / return current if duplicate ref |

**Sources:** `inventory/InventoryService.java`, `InventoryBalance.java`  
**Tests:** `InventoryBalanceTest`, `InventoryConsumeTest`, `InventoryRestockTest`, `InventoryIntegrityTest`, `InventoryConcurrencyFlowTest`

---

## 5. Fulfillment, pick, and package status machines

**Enums:** `FulfillmentStatus`, `PickTaskStatus`, `PackageStatus`  
**Rules:** `FulfillmentStatusTransitions` · **Service:** `FulfillmentService`

### 5.1 Fulfillment lifecycle

```mermaid
stateDiagram-v2
  [*] --> CREATED
  CREATED --> PICKING: pick
  CREATED --> CANCELLED: cancel
  PICKING --> PICKED: all tasks done
  PICKING --> PICKING: more picks
  PICKING --> CANCELLED: cancel
  PICKED --> PACKING: create package
  PICKED --> CANCELLED: cancel
  PACKING --> PACKED: all packages packed
  PACKING --> PACKING: more packs
  PACKING --> CANCELLED: cancel
  PACKED --> DISPATCHED: all packages dispatched
  PACKED --> CANCELLED: cancel
```

| Current | Action | Preconditions | Next | Inventory | Related | Failure |
|---|---|---|---|---|---|---|
| (order) | `create` | Order CONFIRMED/PROCESSING/PARTIALLY_FULFILLED; qty ≤ outstanding | `CREATED` | `ensureReservedQuantity` | items + pick tasks; may `markProcessing` | 409 qty/stock/order |
| `CREATED`/`PICKING` | `pick` | Open FF | `PICKING` | none | task IN_PROGRESS | 409 closed |
| tasks | `completePick` | Not already COMPLETED/SHORT | task COMPLETED or SHORT; FF→`PICKED` when all done | Shortfall → `releaseQuantity` + clamp | — | 409 |
| `PICKED`+ | `createPackage` / `addPackageItem` / `markPacked` | Remaining packable | `PACKING`/`PACKED` | none | packages | 409 |
| `PACKED` pkg | `dispatch` | Package PACKED; no shipment yet | pkg `DISPATCHED`; FF may `DISPATCHED` | `consumeReservation` (movementRef=packageId) | `Shipment` logistics DISPATCHED, booking NOT_BOOKED | 409 |
| open FF | `cancel` | Not DISPATCHED; no dispatched qty; order active | `CANCELLED` | `releaseQuantity` for undispicked requested | sync order progress | 409 if dispatched exists |

### 5.2 Pick tasks

| Status | Meaning |
|---|---|
| `PENDING` | Not started |
| `IN_PROGRESS` | Qty recorded via `pick` |
| `COMPLETED` | `picked ≥ requested` at complete |
| `SHORT` | `picked < requested` (including **zero-pick**) |

Zero-pick → SHORT, release full requested, clamp line to 0 (V19). Residual wave can request remaining ordered − already fulfilled.

### 5.3 Packages

`OPEN` → `PACKED` → `DISPATCHED`. Dispatch creates shipment; cannot cancel fulfillment once dispatched quantity exists.

**Sources:** `fulfillment/FulfillmentService.java`, `FulfillmentStatusTransitions.java`, `PickTask.java`  
**Tests:** `FulfillmentStatusTransitionsTest`, `FulfillmentFlowTest`, `FulfillmentCancelFlowTest`, `SellerWorkflowValidationTest`

---

## 6. Shipping booking and tracking

**Service:** `ShippingService` · **Rank:** `ShipmentStatusRank`  
**Providers:** `MANUAL`, `MOCK` only (live couriers **not** verified).

### 6.1 Shipment creation

Created on package **dispatch**: logistics status `DISPATCHED`, booking `NOT_BOOKED`, `bookingVersion=0`. Internal shipment state ≠ external courier confirmation.

### 6.2 Booking

| Current booking | Action | Preconditions | Next booking | Inventory | Related | Failure |
|---|---|---|---|---|---|---|
| `NOT_BOOKED`/`FAILED`/`CANCELLED` | `book` | Logistics ≠ DELIVERED; provider **not** MANUAL | `PENDING`→`BOOKED` or `FAILED` | none | version++ on success; logistics BOOKED; sync/exception on fail | Provider fail → FAILED persisted |
| same | `bookManual` | Same bookable gate; MANUAL provider | `BOOKED` | none | local AWB; version++; tracking BOOKED | 400/409 |
| `BOOKED`/`FAILED` | `cancelBooking` | Logistics ≠ DELIVERED | booking `CANCELLED`; logistics CANCELLED | none | optional remote cancel (MOCK) | 409 DELIVERED; remote fail surfaces |

`book()` rejects MANUAL (“use manual booking”). Idempotent book ops use shipment-scoped keys.

### 6.3 Labels

Requires booking `BOOKED`. Label reused for current `bookingVersion`. PDF ≤ 5MB, must start `%PDF`. New successful booking version needs a new label generation for that version.

### 6.4 Tracking (monotonic)

Raw events retained; derived logistics status advances only if `ShipmentStatusRank.mayAdvance`:

| Rank examples | Value |
|---|---:|
| DISPATCHED | 5 |
| BOOKED / LABEL_CREATED | 10 |
| PICKED_UP | 20 |
| IN_TRANSIT | 30 |
| OUT_FOR_DELIVERY | 40 |
| DELIVERY_FAILED | 45 |
| RETURN_TO_ORIGIN | 50 |
| CANCELLED | 90 |
| DELIVERED | 100 |

**Terminal:** `DELIVERED` / `CANCELLED` logistics reject lower non-matching incoming statuses (out-of-order stale events do not regress).

| Provider | Sync tracking | Manual events |
|---|---|---|
| MOCK | Allowed (synthetic) | Allowed |
| MANUAL | **400** — add events manually | Allowed |

**Sources:** `shipping/ShippingService.java`, `ShipmentStatusRank.java`, `shipping/provider/*`  
**Tests:** `ShippingFlowTest`, `ShippingReliabilityTest`

---

## 7. Customer returns and RTO

**Rules:** `ReturnStatusTransitions` · **Service:** `ReturnService`  
**Types:** `CUSTOMER_RETURN`, `RTO` · **Dispositions:** `RESTOCK`, `DAMAGED`, `DEFECTIVE`, `MISSING_PARTS`, `DISPOSE`, `QUARANTINE`

### 7.1 Lifecycles

**Customer return:** starts `REQUESTED` → approve → `APPROVED` → in transit → `RECEIVED` → inspect → `COMPLETED` (or reject/cancel paths).

**RTO:** starts **`IN_TRANSIT`** (skips approve); shipment must not be logistics `DELIVERED` or `CANCELLED`; **one RTO per shipment** (DB unique + service check → 409).

### 7.2 Transition table (condensed)

| Current | Action | Preconditions | Next | Inventory | Related | Failure |
|---|---|---|---|---|---|---|
| (order) | create customer return | qty ≤ dispatched − already requested | `REQUESTED` | none yet | return + items | 409 over qty |
| (shipment) | create RTO | shipment eligible; no existing RTO | `IN_TRANSIT` | none yet | return | 409 second RTO / delivered |
| `REQUESTED` | approve / reject | customer return | `APPROVED` / `REJECTED` | none | — | 409 |
| `IN_TRANSIT` | receive | each item once | `RECEIVED` | none | received qty | 409 duplicate receive |
| `RECEIVED`/`INSPECTING` | inspect | — | `INSPECTING` | RESTOCK → `restock` ref `returnId:itemId` | disposition set | 409; restocked immutable |
| `INSPECTING` | complete | all disposed; accepted+rejected cover received; RESTOCK restocked==accepted | `COMPLETED` | none extra | — | 409 incomplete |

**RESTOCK** increases OH (idempotent per ref). **DAMAGED / QUARANTINE / etc.** do not restock. After restock, that item’s stock decision cannot be changed.

**Sources:** `returns/ReturnService.java`, `ReturnStatusTransitions.java`  
**Tests:** `ReturnStatusTransitionsTest`, `ReturnFlowTest`, `ReturnIntegrityTest`

---

## 8. Batches and exceptions

### 8.1 Batches — `FulfillmentBatchService`

**Statuses:** `OPEN` → `PROCESSING` (`start`) → `COMPLETED`; `cancel` → `CANCELLED` (not from COMPLETED).

| Current | Action | Preconditions | Next | Inventory | Related | Failure |
|---|---|---|---|---|---|---|
| — | create | warehouse | `OPEN` | none | batch | — |
| `OPEN` | add/remove orders | Same WH as all lines; not cancelled; membership rules | `OPEN` | none | membership | 409 |
| `OPEN` | start | ≥1 order typical | `PROCESSING` | none | — | 409 |
| `PROCESSING` | complete | ≥1 order; outstanding pick == 0; finished pick work exists | `COMPLETED` | none | — | 409 if outstanding pick |
| any ≠ COMPLETED | cancel | — | `CANCELLED` | none | — | 409 if completed |

**Picklist quantity:** `max(0, ordered − Σ pickedQuantity on non-cancelled FFs)` for orders in CONFIRMED/PROCESSING/PARTIALLY_FULFILLED; aggregated by SKU. Authenticated HTML/JSON picklist.

### 8.2 Exceptions — `OrderExceptionService`

**Statuses:** `OPEN` → `RESOLVED` only.

| Action | Behavior |
|---|---|
| `create` | Description required (API); optional order/channel |
| `ensureOpenForSource` | Dedupes OPEN by `sourceReference` (REQUIRES_NEW) |
| `resolve` | Backend **note optional**; SPA **requires** a non-empty resolution note before calling API |

**Known gap (F-35):** not every failure path creates an exception (e.g. some bulk/stock shortage cases).

**Sources:** `orderops/FulfillmentBatchService.java`, `OrderExceptionService.java`  
**Tests:** `BatchPicklistCompletionFlowTest`, `OrderOpsFlowTest`

---

## 9. Tag Loop

**Statuses:** `TagLoopJobStatus` — `CREATED` → `SOURCE_LOADED` → `TEMPLATE_READY` → `RECONCILED` → `ASSIGNED` → `GENERATED` → `REUPLOAD_VALIDATED` → `COMPLETED`; also `FAILED` in enum/transitions.

| Current | Action | Preconditions | Next | Inventory | Related | Failure |
|---|---|---|---|---|---|---|
| `CREATED`+ | upload source/template, reconcile, assign, generate | Transition map | advances along chain | none | files in LabelStorage; rows/assignments | 409 bad state / 413 size |
| `GENERATED` | re-upload validate | — | match → `REUPLOAD_VALIDATED`; **mismatch keeps GENERATED** | none | `reuploadMatch=false`; audit `REUPLOAD_VALIDATION_FAILED` | complete blocked 409 until match |
| `REUPLOAD_VALIDATED` | complete | — | `COMPLETED` | none | — | — |

**Schema-only / unused in normal APIs:** `TagLoopJob.markFailed` / row `EXCLUDED` (F-57).  
**Boundary:** portal upload of generated workbook remains **manual** outside the app.

**Sources:** `marketplace/myntra/tagloops/TagLoopWorkflowService.java`, `TagLoopJobStatusTransitions.java`  
**Tests:** `TagLoopFlowTest`, `TagLoopLifecycleIntegrityFlowTest`, `TagLoopAssignValidationFlowTest`

---

## 10. Marketplace sync and inbound events

### 10.1 Sync operations

**Statuses (persisted):** `PENDING`, `PROCESSING`, `SUCCEEDED`, `FAILED`, `RETRY_SCHEDULED`, `CANCELLED`.  
API clients see `RETRY_SCHEDULED` as **`FAILED_RETRYABLE`** (`SyncStatusApi`) — the name is historical; **nothing is auto-scheduled**.  
**Lease:** ~**15 minutes** (`MarketplaceSyncTx.PROCESSING_LEASE`). Expired PROCESSING → `FAILED` / `RETRY_SCHEDULED` with lease-expired semantics; reclaim via **explicit** retry / same idempotency key where supported.

### 10.2 Inbound events

**Statuses:** `RECEIVED`, `PROCESSING`, `SUCCEEDED`, `FAILED`, `DUPLICATE`, `IGNORED`  
Stale PROCESSING (~15 min) can be marked failed then replayed.  
**Replay eligible:** FAILED, RECEIVED, stale PROCESSING — **not** SUCCEEDED, DUPLICATE, IGNORED, or raw-capture types designed as investigation-only.

### 10.3 Myntra callbacks

`MyntraCallbackService`: `x-api-key` → raw capture → classify. Unverified schema → **`IGNORED`**, `replayEligible=false`, **no order mutation**. Production callback contracts remain **external / unverified**.

### 10.4 Which Myntra ops mutate internal orders

| Operation | Internal order effect |
|---|---|
| `acceptOrder` | May release hold; confirm from NEW |
| `rejectOrder` | Cancel (409 if cancel blocked after external success) |
| RTD / `cancelItems` / RTS packet advances | **No** automatic full internal order linkage (intentional without verified mapping) |

**Sources:** `marketplace/*`, `myntra/MyntraCallbackService.java`, `MyntraOperationsService.java`  
**Tests:** `MarketplaceReliabilityTest`, `MyntraCallbackInboundFlowTest`, `MyntraMarketplaceFlowTest`  
**Docs:** [integrations/myntra-ppmp-v4.md](integrations/myntra-ppmp-v4.md)

---

## 11. Cross-module scenarios

### 1. Manual order: create → confirm → pick → pack → dispatch

**Start:** Active SKU/WH with available stock.  
**Path:** `OrderService.create` → `confirm` → `FulfillmentService.create` → pick/complete → package/pack → `dispatch` → optional `ShippingService.book`.  
**Statuses:** NEW→CONFIRMED→PROCESSING→…→FULFILLED when fully dispatched.  
**Inventory:** reserve on confirm; consume on dispatch.  
**Fail:** insufficient A on confirm; bad FF transitions.

### 2. Marketplace ingest → confirm → fulfillment

**Start:** ACTIVE MOCK (or mapped) connection.  
**Path:** ingest/`importOrder` → `createChannelImport` (NEW, **no** reserve) → operator confirm → same as fulfillment.  
**Fail:** duplicate external id; unmapped SKU/WH → exception types possible.

### 3. Hold then reopen or confirm from hold

Hold: NEW→ON_HOLD, **no** inventory. Reopen→NEW. Confirm from ON_HOLD→CONFIRMED + reserve (allowed).

### 4. Insufficient inventory on confirm

`reserve` throws 409; order stays prior status (NEW/ON_HOLD). No partial reservation commit for the failed confirm unit of work.

### 5. Short-pick then second wave

Complete pick SHORT → release shortfall + clamp → later `create` fulfillment for remaining outstanding → pick/pack/dispatch. Order may stay PARTIALLY_FULFILLED until full dispatch.

### 6. Cancel before FF vs after partial dispatch

**Before FF / no dispatched qty:** cancel open FFs then `releaseAllForReference` if previously confirmed+.  
**After dispatched qty on a FF:** order cancel **409**; cannot release consumed deductions via cancel.

### 7. Booking failure then rebook

Book → FAILED persisted (+ exception path). Rebook allowed from FAILED/CANCELLED/NOT_BOOKED. Success increments `bookingVersion`.

### 8. Out-of-order tracking

Lower-rank event after higher logistics: **ignored for derived status** (event may still store). DELIVERED/CANCELLED do not reopen.

### 9. Customer return RESTOCK

Receive → inspect RESTOCK → `restock` OH↑ → complete. Duplicate restock same ref idempotent.

### 10. Customer return DAMAGED / QUARANTINE

Inspect non-RESTOCK → no OH increase → complete when quantities accounted.

### 11. RTO after unsuccessful delivery

Shipment not DELIVERED/CANCELLED → create RTO IN_TRANSIT → receive/inspect/restock as dispositioned.

### 12. Second RTO same shipment

**409** (service + unique constraint).

### 13. Batch complete with outstanding pick

**409** — `totalOutstandingPick` must be 0 and finished pick work required.

### 14. Marketplace sync failure + explicit retry

FAILED / RETRY_SCHEDULED / lease expired → operator or API retry / new attempt with idempotency; **not** a background auto-scheduler guarantee.

### 15. Callback unknown schema

Captured → `IGNORED` → no business mutation; replay refused for investigation-only raw paths.

### 16. Tag Loop re-upload fail then correct

Mismatch keeps GENERATED; upload corrected file → REUPLOAD_VALIDATED → complete. Portal upload still manual after download.

---

## 12. Failure, retry, and recovery guide

| Situation | What happened | Safe next step |
|---|---|---|
| **Rejected before mutation** | Validation/transition/stock 4xx; TX rolled back | Fix input; retry freely |
| **Mutation OK, UI refresh failed** | Backend committed; SPA may show `refreshWarning` (AB) | Retry **load**, not blindly re-submit mutating action |
| **External call failed, failure persisted** | e.g. booking FAILED, sync FAILED | Read failure record; rebook/retry explicitly |
| **Inbound captured but IGNORED** | Unverified schema by design | Investigate payload; do **not** expect order changes |
| **PROCESSING under valid lease** | Another worker holds ~15 min lease | Wait or observe; avoid parallel conflicting retries |
| **Lease expired** | Stale PROCESSING marked failed/retryable | Explicit replay/retry |
| **Idempotent safe retry** | Activity keys, restock/write-off refs, book keys, inbound digest | Retry returns same logical result |
| **Do not blind-retry** | Uncertain external side effect without idempotency / after partial success | Check sync/inbound/shipment state first |

There is **no** claim of a general automatic retry worker that re-drives all FAILED syncs without operator/API action.

---

## 13. OWNER / MEMBER responsibility reference

Authoritative detail: [authorization-matrix.md](authorization-matrix.md).

| OWNER-only (examples) | MEMBER daily ops (examples) |
|---|---|
| Channel create/update/status | Catalog, warehouses, inventory movements |
| Marketplace / Myntra credentials & tokens | Orders confirm/hold/cancel/bulk |
| Courier configuration | Fulfillment pick/pack/dispatch |
| Invite/deactivate members; deactivate tenant | Shipping book/label/track (configured couriers) |
| | Returns/RTO, batches, exceptions, Tag Loop ops |
| | Non-credential marketplace/Myntra operational calls |

Public Myntra callbacks use **API key**, not JWT roles.

---

## 14. Known limitations and unverified behavior

Preserved from the stability gate — not silently promoted:

- Production Myntra approval / verified callback business processing — **external / unverified**.
- RTD / `cancelItems` internal linkage incomplete by design until mapping evidence.
- Live courier networks — **not** implemented; MOCK/MANUAL only.
- P2-2: manual **reserve** under order UUID can strand confirm.
- F-35: incomplete automatic exception coverage.
- F-57: Tag Loop `FAILED` / `EXCLUDED` largely unused.
- Single-instance throttle/rate/token JVM state; local LabelStorage.
- Exception resolve note required in **UI**, optional in **API**.
- Seller acceptance and full browser a11y — out of scope here.

**Unverified / needs investigation** if observed differently in a future revision: any partner-specific callback field mapping beyond current IGNORED path; live courier webhook semantics beyond MOCK.

---

## 15. Source-code reference index

| Area | Primary types | Key tests |
|---|---|---|
| Orders | `OrderStatusTransitions`, `OrderService` | `OrderStatusTransitionsTest`, `OrderFlowTest`, `OrderLifecycleConcurrencyFlowTest` |
| Inventory | `InventoryService`, `InventoryBalance` | `Inventory*Test`, `InventoryConcurrencyFlowTest` |
| Fulfillment | `FulfillmentStatusTransitions`, `FulfillmentService`, `PickTask` | `Fulfillment*Test`, `FulfillmentCancelFlowTest` |
| Shipping | `ShippingService`, `ShipmentStatusRank` | `ShippingFlowTest`, `ShippingReliabilityTest` |
| Returns | `ReturnStatusTransitions`, `ReturnService` | `Return*Test` |
| Batches / exceptions / activity | `FulfillmentBatchService`, `OrderExceptionService`, `OrderActivityService` | `BatchPicklistCompletionFlowTest`, `OrderOpsFlowTest`, `OrderTimelineIntegrityFlowTest` |
| Tag Loop | `TagLoopWorkflowService`, `TagLoopJobStatusTransitions` | `TagLoop*Test` |
| Marketplace / Myntra | `MarketplaceSyncTx`, `MyntraCallbackService`, `MyntraOperationsService` | `MarketplaceReliabilityTest`, `MyntraCallbackInboundFlowTest`, `MyntraMarketplaceFlowTest` |
| Seller path | — | `SellerWorkflowValidationTest` |
| AuthZ | controllers `@PreAuthorize`, `SecurityConfig` | `RoleAuthorizationFlowTest`, `AccountLifecycleFlowTest` |

---

## Document control

| Item | Value |
|---|---|
| Assignment | AF — Status and Scenario Handbook |
| Nature | Documentation / source-learning only |
| Application code / tests / migrations changed | **None** |
| Related guide | [product-guide.md](product-guide.md) |
