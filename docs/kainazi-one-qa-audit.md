# Kainazi One — Independent Functional & Reliability Audit

- **Date:** 2026-12-12
- **Commit audited:** `a6d3fcb` (working tree clean before and after the audit)
- **Scope:** Spring Boot backend (`backend/`) and Angular frontend (`frontend/`), their tests, configuration and migrations
- **Independence:** every finding below was derived from the source, tests, configuration and my own executions. No other reviewer's report, note or recommendation was read. No repository file was modified.

---

## 1. How the audit was done

| Step | What I did |
|---|---|
| Code reading | Read the service, controller, entity, repository and migration code for identity, tenancy, inventory, orders, order operations, fulfillment, returns, shipping, marketplace, Myntra PPMP and Tag Loops; read the Angular services, the auth layer, routes and the order, fulfillment, shipping, batch and Tag Loop components. |
| Execution | Started the backend on a private port against a throwaway MySQL 8.4 container and drove it over HTTP with scripts (10 batches, several hundred calls). A local fake HTTP server stood in for Myntra/Mockify. |
| Test review | Read what the backend and frontend tests assert, not just whether they pass. |

**Limits you should know about**

- The machine has no JDK 21 compiler (only a JRE), so I ran the classes already compiled in `backend/target/classes`. They were built about three minutes after the sources in the same checkout, and every behaviour I observed matched the source I had read.
- The frontend was **not** executed (`node_modules` is not installed). Frontend findings are from code reading and are labelled as such.
- The existing automated tests were not run (they need the JDK and Testcontainers). Coverage conclusions come from reading them.
- Real Myntra/Mockify endpoints were not called.

**Status labels used below**

- **REPRODUCED** — observed against the running backend; the script is named.
- **CONFIRMED BY CODE** — follows directly from the code but was not executed (mostly frontend).
- **SUSPECTED** — plausible from the code, not reproduced.

**Severity scale**

- **P0** — data loss or security breach in ordinary use with no workaround. *None found.*
- **P1** — a core workflow is broken, or stock/money/tenant data can become wrong.
- **P2** — significant defect with a workaround, or a failure that needs an unusual but realistic trigger.
- **P3** — minor defect, validation gap or misleading behaviour.

Reproduction scripts are saved next to this report in `repro/` (`lib.py`, `t1.py` … `t10.py`, `fake.py`). They expect the backend on `127.0.0.1:18081`.

---

## 2. Summary

| Severity | Count | Reproduced | Confirmed by code | Suspected |
|---|---|---|---|---|
| P1 | 10 | 10 | 0 | 0 |
| P2 | 30 | 25 | 3 | 2 |
| P3 | 18 | 17 | 1 | 0 |

**The ten P1 findings**

| ID | Finding | Area |
|---|---|---|
| F-01 | Any server error, unknown URL or wrong HTTP method is returned as `401 Authentication required` | Platform |
| F-02 | Creating a package without typing a reference crashes (the UI default) | Packing |
| F-03 | A second fulfillment for the same order is always rejected | Fulfillment |
| F-04 | A short pick permanently strands the unpicked quantity; the only exit is cancelling a partly shipped order | Picking |
| F-05 | "Assign warehouse" on a confirmed order leaves the reservation in the old warehouse and blocks dispatch | Bulk operations |
| F-06 | Order total ignores line discount and line tax; the UI preview shows a different number | Orders |
| F-07 | Concurrent return inspections restock the same units several times | Returns |
| F-08 | Confirm and cancel at the same time: cancel reports success but the order ends CONFIRMED with stock reserved | Orders |
| F-09 | A completed Tag Loop job can be reopened and completed again with a second set of reserved numbers | Tag Loops |
| F-10 | Numeric Pack Log IDs are read as scientific notation, corrupting them and rejecting distinct IDs as duplicates | Tag Loops |

**What held up well**

- Tenant isolation on the core entities: 24 cross-tenant read and write attempts (orders, fulfillments, pick tasks, shipments, returns, SKUs, warehouses, inventory, batches, users, Tag Loop jobs) were all refused. 23 returned 404 or an empty result; one returned 409 instead of 404 (F-55).
- The OWNER-only endpoints I tried as a MEMBER (channel creation, member creation, courier configuration) returned 403.
- Stock cannot be issued below zero, and returns beyond the dispatched quantity are rejected.
- Myntra sync failures are recorded with an attempt count and succeed on retry; unauthenticated callbacks are refused for PRODUCTION connections.

---

## 3. P1 findings

### F-01 — Server errors, unknown URLs and wrong methods are returned as `401 Authentication required`

- **Severity / status:** P1 — REPRODUCED (`t1.py`, `t5.py`, `t7.py`)
- **Reference:** `backend/src/main/java/com/kainazi/one/security/SecurityConfig.java` `securityFilterChain` (lines 38–50); `security/JwtAuthenticationFilter.java` (a `OncePerRequestFilter`, so it does not run on the error dispatch); `web/ApiExceptionHandler.java` (no catch-all handler); `frontend/src/app/core/auth.interceptor.ts`.
- **Reproduction**
  1. Log in and call `GET /api/does-not-exist` with a valid token → `401 {"error":"Authentication required"}`.
  2. Call `DELETE /api/orders/{uuid}` (unsupported method) → 401.
  3. Trigger any unhandled exception, for example F-02 → 401. The server log shows the real `StringIndexOutOfBoundsException`.
- **Expected:** 404, 405 and 500 respectively, in the `{error, status}` shape.
- **Actual:** the container forwards to `/error`; that dispatch is not authenticated and `/error` is not permitted, so the entry point answers 401.
- **Consequences**
  - Every server bug looks like a session problem to users and support.
  - The Angular interceptor reacts to 401 by refreshing the token and **re-sending the original request**, including non-idempotent POSTs.
- **Missing tests:** an authenticated request to an unknown route asserting 404; a controller that throws a runtime exception asserting 500; an interceptor spec asserting that a 500 is not retried.
- **Recommended fix:** permit the error dispatch in the security chain (`dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()` or permit `/error`), and add a catch-all `@ExceptionHandler(Exception.class)` that logs and returns a 500 `ApiError`.

### F-02 — Creating a package without a reference crashes

- **Severity / status:** P1 — REPRODUCED (`t1.py`)
- **Reference:** `fulfillment/FulfillmentService.java` `createPackage` (lines 254–256); `frontend/src/app/features/fulfillment/fulfillment-detail.ts` `createPackage`.
- **Reproduction**
  1. Confirm an order, create a fulfillment, pick and complete the pick tasks.
  2. `POST /api/fulfillments/{id}/packages` with `{}` or `{"weightKg":1.5}`. This is what the UI sends when the reference field is left blank.
- **Expected:** a package with an auto-generated reference.
- **Actual:** `nextNumber(...,"PKG").substring(0, 20)` runs on a 14–16 character string and throws `StringIndexOutOfBoundsException: Range [0, 20) out of bounds for length 16`. The client receives the misleading 401 from F-01.
- **Workaround:** type a package reference.
- **Missing test:** `FulfillmentFlowTest` always sends `packageReference`; add a case with an empty body.
- **Recommended fix:** remove the `substring` (or use `Math.min(candidate.length(), 40)`).

### F-03 — A second fulfillment for the same order is always rejected

- **Severity / status:** P1 — REPRODUCED (`t1.py`)
- **Reference:** `fulfillment/FulfillmentService.java` `create` (line 165) calls `order/OrderService.java` `markProcessing` (lines 369–382), which throws unless the order is `CONFIRMED`.
- **Reproduction**
  1. Confirm an order for quantity 4.
  2. Create a fulfillment for 2 units → 201; the order becomes `PROCESSING`.
  3. Create a fulfillment for the remaining 2 units (explicit items or the default).
- **Expected:** a second fulfillment; `canCreateFulfillment` explicitly allows `PROCESSING` and `PARTIALLY_FULFILLED`.
- **Actual:** `409 Only CONFIRMED orders can move to processing`. Split shipments are impossible.
- **Missing test:** two fulfillments for one order, each for part of the quantity.
- **Recommended fix:** in `create`, call `markProcessing` only when the order is `CONFIRMED` (or make `markProcessing` a no-op for `PROCESSING`/`PARTIALLY_FULFILLED`).

### F-04 — A short pick permanently strands the unpicked quantity

- **Severity / status:** P1 — REPRODUCED (`t1.py`)
- **Reference:** `fulfillment/PickTask.java` `complete` (lines 147–157); `fulfillment/FulfillmentItemRepository.java` `sumRequestedForOrderItem` (lines 17–32) counts the *requested* quantity of every non-cancelled fulfillment; no code path ever sets `FulfillmentStatus.CANCELLED`.
- **Reproduction**
  1. Confirm an order for 5 units, create a fulfillment, record a pick of 3 and complete the task (status `SHORT`).
  2. Pack and dispatch the 3 units.
  3. Try to create a fulfillment for the remaining 2 units.
- **Expected:** the 2 unpicked units can be fulfilled later, or the fulfillment can be cancelled to free them.
- **Actual**
  - The fulfillment is `DISPATCHED`, the order is `PARTIALLY_FULFILLED`, and 2 units stay reserved.
  - Creating a fulfillment returns `409 No outstanding order quantities remain to fulfill`.
  - There is no cancel-fulfillment endpoint. The only exit is cancelling the order, which labels a partly shipped order `CANCELLED`.
- **Missing test:** short pick followed by fulfilling the remainder; the existing test stops at asserting `SHORT`.
- **Recommended fix:** count picked (not requested) quantity for completed short picks when computing outstanding quantity, and add a cancel-fulfillment operation.

### F-05 — "Assign warehouse" on a confirmed order blocks dispatch

- **Severity / status:** P1 — REPRODUCED (`t2.py`)
- **Reference:** `orderops/OrderOpsHooksImpl.java` `assignWarehouse` (lines 96–114); `order/OrderService.java` `eligibilityReason` (lines 543–549).
- **Reproduction**
  1. Confirm an order in warehouse 1 (2 units reserved there).
  2. Bulk preview `ASSIGN_WAREHOUSE` to warehouse 2 → "Eligible". Run the bulk action → success.
  3. Create a fulfillment, pick, pack and dispatch.
- **Expected:** the action is refused for orders with reservations, or the reservation moves to the new warehouse.
- **Actual**
  - The order lines point to warehouse 2; the reservation stays in warehouse 1; warehouse 2 has nothing reserved.
  - Dispatch fails with `404 Active reservation not found`.
  - Warehouse 1 stock stays reserved until the order is cancelled.
- **Missing test:** assign warehouse after confirmation, then dispatch; assert reservations per warehouse.
- **Recommended fix:** allow the action only for `NEW`/`ON_HOLD` orders, or release and re-reserve in the same transaction and reject orders that already have fulfillments.

### F-06 — Order total ignores line discount and line tax

- **Severity / status:** P1 — REPRODUCED for the backend (`t1.py`); UI mismatch CONFIRMED BY CODE
- **Reference:** `order/OrderService.java` `createInternal` (lines 201–231); `order/OrderMoney.java` `orderTotal` (lines 44–51); `frontend/.../orders/order-validation.ts` `previewLineTotal`; `frontend/.../orders/order-form.ts` `previewTotal`.
- **Reproduction:** create an order with one line: quantity 2, unit price 100, line discount 30, line tax 18, no order-level amounts.
- **Expected:** total 188.00, matching the line total and the UI preview.
- **Actual:** the line total is stored as 188.00 but the order is stored with subtotal 200.00 and **total 200.00**. The form preview shows 188.00 before saving.
- **Also affected:** marketplace imports, which pass line discount and tax through the same code.
- **Missing test:** `OrderServiceTest.createsManualOrderWithBackendTotalsAndSnapshots` uses no line discount or tax; add one that does and assert total equals the sum of line totals plus order-level amounts.
- **Recommended fix:** decide one rule (sum of line totals, then order-level discount, tax and shipping) and apply it in both `OrderService` and the form preview.

### F-07 — Concurrent return inspections restock the same units several times

- **Severity / status:** P1 — REPRODUCED (`t3.py`)
- **Reference:** `returns/ReturnService.java` `inspect` (lines 334–428) loads the return through `requireReturn` (lines 471–474) without a lock; `returns/ReturnRepository.java` `findByIdAndTenantIdForUpdate` (lines 18–20) exists but is never used; `ReturnItem` has no version column.
- **Reproduction**
  1. Ship 3 units, create a customer return, approve, mark in transit and receive 3.
  2. Send six `POST /api/returns/{id}/inspect` requests at the same time, each with disposition `RESTOCK` and restock quantity 3.
- **Expected:** one succeeds; the others get "already restocked". On-hand rises by 3.
- **Actual:** all six returned 200. On-hand went from **95 to 113** (+18). The return item shows `restockedQuantity: 3`.
- **Realistic triggers:** double click, two tabs, or the automatic retry described in F-01.
- **Missing test:** parallel inspect requests asserting a single restock movement.
- **Recommended fix:** load the return with the existing pessimistic-lock query in `receive`, `inspect` and `complete`, and add `@Version` to `SalesReturn`/`ReturnItem`.

### F-08 — Confirm and cancel at the same time: cancel reports success but the order ends CONFIRMED

- **Severity / status:** P1 — REPRODUCED, 25 of 25 attempts (`t6.py`)
- **Reference:** `order/OrderService.java` `confirm` (lines 290–316) and `cancel` (lines 342–358); `order/SalesOrder.java` has no `@Version` and the order row is not locked.
- **Reproduction:** for a `NEW` order, send `POST /confirm` and `POST /cancel` simultaneously.
- **Expected:** one request wins and the other gets 409.
- **Actual:** both return 200. Cancel sees `NEW`, releases nothing and writes `CANCELLED`; confirm reserves stock and writes `CONFIRMED` last. The user who cancelled was told it succeeded, yet the order is confirmed and holding stock.
- **Realistic triggers:** two operators, or a bulk action overlapping a single action.
- **Missing test:** concurrent state transitions on one order.
- **Recommended fix:** add `@Version` to `SalesOrder` (map the optimistic-lock failure to 409) or load the order `FOR UPDATE` in every transition.

### F-09 — A completed Tag Loop job can be reopened and completed again

- **Severity / status:** P1 — REPRODUCED (`t7.py`)
- **Reference:** `marketplace/myntra/tagloops/TagLoopWorkflowService.java` `validateReupload` (lines 439–519; lines 441–443 allow `COMPLETED`); `TagLoopJob.java` `applyReupload` (lines 338–344) always sets `REUPLOAD_VALIDATED`.
- **Reproduction**
  1. Complete a job (values `MP0500…` reserved).
  2. Upload any workbook to `/reupload` → the job status becomes `REUPLOAD_VALIDATED` while `completedAt` stays set.
  3. `POST /assign` with start `MP0900` → 200, rows reassigned. `POST /generate`, then `POST /complete` → 200.
- **Expected:** a completed job is closed; re-upload validation must not change its status.
- **Actual:** the same Pack Log IDs now hold **two** reserved Tag Loop sets (`MP0500…` and `MP0900…`), and the job's rows no longer match the workbook that was uploaded to the portal.
- **Missing test:** re-upload against a completed job; assert the status stays `COMPLETED` and `assign` returns 409.
- **Recommended fix:** in `validateReupload`, record the result without changing the status when the job is `COMPLETED` (or refuse it), and guard `assign`/`generate` with `assertMutable`.

### F-10 — Numeric Pack Log IDs are corrupted to scientific notation

- **Severity / status:** P1 — REPRODUCED (`t7.py`)
- **Reference:** `marketplace/myntra/tagloops/TagLoopWorkbookIO.java` `cellString` (lines 248–253) uses `DataFormatter.formatCellValue`.
- **Reproduction:** import a source workbook whose Pack Log ID cells are numbers: `123456789012345`, `123456789012346`, `1234567890`, `12.50`.
- **Expected:** IDs read exactly as stored.
- **Actual**
  - Both 15-digit IDs are read as `1.23457E+14`; the second row is rejected as `DUPLICATE_PACK_LOG_ID`.
  - `12.50` is read as `12.5`.
  - The corrupted value is what gets written into the generated workbook.
- **Applies to:** any numeric cell longer than 11 digits in the Pack Log ID, SKU or Tag Loop columns, including re-upload validation.
- **Missing test:** `TagLoopWorkbookIOTest` uses text cells only; add numeric and long-numeric cells.
- **Recommended fix:** for numeric cells, format with `BigDecimal.valueOf(cell.getNumericCellValue()).toPlainString()` (strip a trailing `.0`), and evaluate formula cells explicitly.

---

## 4. P2 findings

### Tag Loops

#### F-11 — A job can be completed after re-upload validation failed
- **Status:** REPRODUCED (`t7.py`). UI gating CONFIRMED BY CODE.
- **Reference:** `TagLoopWorkflowService.complete` (lines 521–572) does not read `reuploadMatch`; `tag-loop-workflow.html` line 224 enables "Mark complete" whenever a generated checksum exists.
- **Reproduction:** generate a workbook, re-upload a file with different Tag Loop values → `reuploadMatch: false`, status `REUPLOAD_VALIDATED`. `POST /complete` → 200 `COMPLETED`.
- **Expected:** completion blocked, or an explicit override recorded, when the last validation failed. The status name should not say "validated" for a mismatch.
- **Actual:** numbers are reserved although the checked file does not match.
- **Missing test:** mismatch followed by complete.
- **Fix:** refuse `complete` when `reuploadMatch` is `false`; keep the status `GENERATED` on mismatch.

#### F-12 — Re-importing a corrected source file into the same job fails
- **Status:** REPRODUCED (`t7.py`).
- **Reference:** `TagLoopWorkflowService.importSource` (lines 122 and 151); `TagLoopRowRepository.deleteByTenantIdAndJobId` (line 14) is a derived delete, so Hibernate inserts the new rows before deleting the old ones and hits the unique key `(job_id, source_row_number)`.
- **Reproduction:** import a source, then import another source with rows on the same Excel row numbers.
- **Expected:** rows replaced.
- **Actual:** `409 A record with those details already exists`. The user must start a new job.
- **Missing test:** second import into one job.
- **Fix:** use a `@Modifying @Query` bulk delete (or flush after the delete) before inserting.

#### F-13 — After re-assigning, the old workbook is still offered for download
- **Status:** REPRODUCED (`t7.py`). UI gating CONFIRMED BY CODE.
- **Reference:** `TagLoopJob.applyAssignment` (lines 324–328) keeps `generatedStorageKey`/`generatedChecksum`/`reuploadMatch`; `downloadGenerated` (lines 429–436); `tag-loop-workflow.html` line 204.
- **Reproduction:** assign from `MP0001`, generate, assign again from `MP0500`, download without regenerating.
- **Expected:** download unavailable until regenerated.
- **Actual:** status is `ASSIGNED`, yet the download returns the workbook containing `MP0001…`.
- **Missing test:** assign → generate → assign → download.
- **Fix:** clear the generated and re-upload fields in `applyAssignment`, `applyTemplate` and `applySource`.

#### F-14 — In the UI, changing the starting Tag Loop after the first assignment has no effect
- **Status:** CONFIRMED BY CODE.
- **Reference:** `frontend/.../marketplace/tag-loop-workflow.ts` `assign` (lines 165–180) and `openJob` (lines 104–108): `rowEdits` is filled with every row's assigned value and sent back as `rowOverrides` on the next assign.
- **Reproduction (UI):** assign from `MP0001`; change the start value to `MP0500`; click assign again.
- **Expected:** rows renumbered from `MP0500`.
- **Actual (by code):** every row is overridden with its old value, so nothing changes and every row is marked seller-edited.
- **Missing test:** component spec for a second assign with a different start value.
- **Fix:** send only cells the user actually edited (compare with `proposedTagLoop`), and reset `rowEdits` when the start value changes.

#### F-15 — Row overrides are not validated
- **Status:** REPRODUCED (`t7.py`).
- **Reference:** `TagLoopDtos.AssignRequest` (lines 70–73): `rowOverrides` lacks `@Valid`, so the `@NotBlank`/`@Size` rules on `RowAssignment` never run; `TagLoopWorkflowService.assign` (lines 314–318).
- **Reproduction and results**
  - Override with `"   "` → 200; the row is assigned an **empty** Tag Loop and would be generated and reserved as such.
  - Override with no `tagLoop` → `NullPointerException` (seen as 401).
  - Override with 300 characters → `409 A record with those details already exists` (a column overflow reported as a duplicate).
  - Override for an unknown row id → silently ignored.
- **Expected:** 400 with a clear message in each case.
- **Missing test:** each invalid override.
- **Fix:** declare `List<@Valid RowAssignment>`; reject blank values and unknown row ids in the service.

#### F-16 — Uploads above 1 MB are rejected although the feature allows 5 MB
- **Status:** REPRODUCED (`t7.py`).
- **Reference:** `TagLoopWorkflowService.MAX_UPLOAD_BYTES` (line 45, 5 MB); `backend/src/main/resources/application.yml` has no `spring.servlet.multipart` settings, so the framework default of 1 MB applies.
- **Reproduction:** upload a 1.86 MB `.xlsx` as the source.
- **Expected:** accepted, or a clear "file too large" message at the real limit.
- **Actual:** rejected by the framework before the service runs; the client sees 401 (F-01).
- **Missing test:** upload between 1 MB and 5 MB.
- **Fix:** set `spring.servlet.multipart.max-file-size` and `max-request-size`, and handle `MaxUploadSizeExceededException` with a 413 `ApiError`.

### Tenant isolation and security

#### F-17 — The MOCK marketplace adapter shares seeded orders across tenants
- **Status:** REPRODUCED (`t6.py`).
- **Reference:** `marketplace/adapter/MockMarketplaceAdapter.java` `seedOrder`/`fetchOrderDetail` (lines 69–89): one in-memory map keyed only by external order id.
- **Reproduction:** tenant A seeds and imports `EXT-OK-1` with a customer name, phone, email and address. Tenant B maps the same external SKU and warehouse ids on its own MOCK connection and calls `POST /orders/import` with `EXT-OK-1`.
- **Expected:** not found.
- **Actual:** tenant B receives an order containing tenant A's customer name, phone, email and address. Tenant B can also overwrite tenant A's seeded order.
- **Scope:** MOCK channel only, but that channel type is available to every tenant with no environment switch. Treat as P1 if MOCK stays enabled in production.
- **Missing test:** the existing isolation test does not import another tenant's seeded id.
- **Fix:** key the map by connection id plus external id, bound its size, and disable MOCK outside non-production profiles.

#### F-18 — Refresh-token rotation is not atomic and reuse does not revoke the session family
- **Status:** REPRODUCED (`t5.py`).
- **Reference:** `identity/IdentityService.java` `refresh` (lines 88–106).
- **Reproduction:** send five `POST /api/auth/refresh` calls at once with the same cookie → all five return 200 with five different valid refresh tokens. Separately, reuse an already rotated token → 401, but the token issued from it still works.
- **Expected:** one success; reuse of a rotated token revokes the descendants.
- **Actual:** a stolen refresh token used at the same moment as the legitimate one yields parallel valid sessions.
- **Missing test:** concurrent refresh; reuse detection.
- **Fix:** revoke with a conditional update (`… WHERE revoked_at IS NULL`) and proceed only when one row changed; track a family id and revoke the family on reuse.

#### F-19 — No login throttling; refresh cookie is never marked `Secure`
- **Status:** REPRODUCED for throttling (`t5.py`: 25 wrong passwords, all plain 401); CONFIRMED BY CODE for the cookie.
- **Reference:** `identity/IdentityService.login` (lines 75–86); `identity/RefreshCookies.java` (lines 16 and 26, `secure(false)` hard-coded).
- **Expected:** lockout or rate limit after repeated failures; `Secure` cookie outside local development.
- **Missing test:** repeated failed logins; cookie attributes per profile.
- **Fix:** add per-account and per-IP throttling; make `secure` configurable and default it to true.

#### F-20 — Myntra connection base URLs accept internal hosts by default
- **Status:** REPRODUCED (`t8.py`).
- **Reference:** `marketplace/myntra/MyntraCredentials.java` `resolveBaseUri`; `application.yml` `kainazi.myntra.allowed-base-url-hosts` is empty by default.
- **Reproduction:** as an OWNER, save credentials with `baseUrl=http://127.0.0.1:18999`, generate a token and call `GET …/orders/SO-1`.
- **Expected:** private and loopback addresses refused unless explicitly allowed.
- **Actual:** the backend calls the internal address and returns the upstream JSON body to the tenant.
- **Missing test:** credential upsert with loopback, link-local and private addresses.
- **Fix:** ship a non-empty allow-list by default and reject loopback, link-local and private ranges after DNS resolution.

#### F-21 — Myntra callbacks: open on Mockify without a key, stored twice, never processed
- **Status:** REPRODUCED (`t8.py`).
- **Reference:** `MyntraCallbackAuth.isAuthorized` (lines 18–22); `MyntraCallbackService.capture` (lines 78–95).
- **Reproduction:** on a MOCKIFY connection with no `callbackApiKey`, post the same body twice without `x-api-key`.
- **Expected:** authentication or at least duplicate detection; some processing of the event.
- **Actual:** both return 200 and two `RECEIVED` events are stored. They stay `RECEIVED` forever and replay is refused.
- **Result:** Myntra order, cancellation and return notifications never reach the order book; anyone who learns a connection id can fill storage with 1 MB bodies.
- **Missing test:** duplicate callback; processing of a captured event.
- **Fix:** require a callback key for every environment, de-duplicate by payload hash, and add an explicit "needs manual action" surface for captured events.

### Orders and fulfillment

#### F-22 — An order on hold can be confirmed directly
- **Status:** REPRODUCED (`t1.py`).
- **Reference:** `order/OrderStatusTransitions.java` (line 15, `ON_HOLD → CONFIRMED`); `OrderServiceTest.holdsThenConfirms` (line 217) asserts this behaviour.
- **Reproduction:** hold a `NEW` order with reason "fraud check", then `POST /confirm` (single or bulk).
- **Expected:** confirmation refused until the hold is released.
- **Actual:** 200, order `CONFIRMED`, stock reserved. Bulk preview also reports held orders as eligible.
- **Missing test:** the existing test locks the bypass in; replace it with one expecting 409.
- **Fix:** remove `CONFIRMED` from the `ON_HOLD` transitions. Confirm with the product owner first, since a test encodes the current behaviour.

#### F-23 — Cancelling an order leaves its fulfillments open
- **Status:** REPRODUCED (`t10.py`).
- **Reference:** `order/OrderService.cancel` (lines 342–358) releases reservations only; nothing touches fulfillments.
- **Reproduction:** confirm, pick and pack an order, then cancel it.
- **Expected:** the fulfillment is cancelled or the cancel is refused while goods are packed.
- **Actual:** the order is `CANCELLED`; the fulfillment stays `PACKED` in the work list indefinitely. Dispatch then fails with `404 Active reservation not found`.
- **Missing test:** cancel with an open fulfillment.
- **Fix:** cancel open fulfillments in the same transaction (needs the cancel operation from F-04).

#### F-24 — Releasing an order's reservation through the inventory API strands the order
- **Status:** REPRODUCED (`t2.py`).
- **Reference:** `inventory/InventoryService.release` (lines 172–186); `OrderService.reservationReference` (the bare order id).
- **Reproduction:** confirm an order; call `POST /api/inventory/reservations/release` with the order id as `referenceId` (the Reservations page can do this).
- **Expected:** order-owned reservations cannot be released manually.
- **Actual:** the order stays `CONFIRMED` with no reservation; dispatch later fails with `404 Active reservation not found`; the stock can be sold to another order.
- **Missing test:** manual release against an order reference.
- **Fix:** tag system-owned reservations (for example prefix `ORDER:`) and refuse manual release or creation for them.

#### F-25 — Concurrent first stock receipt for a new SKU/warehouse pair fails
- **Status:** REPRODUCED (`t5.py`).
- **Reference:** `inventory/InventoryService.lockOrCreateBalance` (lines 386–397).
- **Reproduction:** eight simultaneous `POST /api/inventory/receive` (5 units each) for a SKU that has no balance row yet.
- **Expected:** all succeed; balance 40.
- **Actual:** one succeeds; seven fail with `CannotAcquireLockException: Deadlock found` (seen as 401). Balance 5. No corruption, but seven legitimate receipts are lost unless retried.
- **Missing test:** parallel first receipts.
- **Fix:** create the row with `INSERT … ON DUPLICATE KEY UPDATE` (or insert in a separate short transaction) before locking, and retry on deadlock.

#### F-26 — Stock of an archived SKU can neither be restocked from a return nor written off
- **Status:** REPRODUCED (`t9.py`).
- **Reference:** `inventory/InventoryService.applyOnHand` (line 350) requires an active SKU for every movement, including `restock` (lines 211–229).
- **Reproduction:** ship a SKU, archive it, receive an RTO and inspect with `RESTOCK`; also try `POST /api/inventory/issue` for the archived SKU.
- **Expected:** returns and write-offs remain possible.
- **Actual:** both return `400 Archived SKUs cannot receive stock operations`. Archiving has no check for remaining stock, open orders or reservations.
- **Missing test:** return and issue after archive.
- **Fix:** allow outbound movements and return restocks for archived SKUs, or block archiving while stock or open orders exist.

### Returns

#### F-27 — Re-inspection can contradict a restock that already happened
- **Status:** REPRODUCED (`t3.py`).
- **Reference:** `returns/ReturnService.inspect` (lines 355–393); `ReturnItem.inspect` (lines 176–194).
- **Reproduction:** inspect with accepted 2, `RESTOCK`, restock 2 (on-hand +2). Inspect again with accepted 0, rejected 2, `DAMAGED`. Complete the return.
- **Expected:** refused, or the restock reversed.
- **Actual:** the item ends as accepted 0, rejected 2, disposition `DAMAGED`, **restocked 2**; the 2 units stay in sellable stock.
- **Missing test:** inspect → restock → re-inspect with another disposition.
- **Fix:** once `restockedQuantity > 0`, refuse changes that reduce accepted below restocked or change the disposition.

#### F-28 — The same shipment can be RTO'd twice, blocking the RTO of another shipment
- **Status:** REPRODUCED (`t3.py`).
- **Reference:** `returns/ReturnService.createRto` (lines 182–255) and `assertEligible` (lines 448–460): eligibility is per order item across all shipments.
- **Reproduction:** ship 4 units of one line in two packages (2 + 2). Create an RTO for shipment A twice, then for shipment B.
- **Expected:** the second RTO for shipment A is refused.
- **Actual:** both RTOs for A are created (4 units against a 2-unit shipment); the RTO for B is refused with "eligible=0".
- **Missing test:** duplicate RTO for one shipment.
- **Fix:** compute eligibility per shipment (shipment quantity minus active return quantity for that shipment).

### Shipping

#### F-29 — Shipment status moves backwards
- **Status:** REPRODUCED (`t2.py`).
- **Reference:** `shipping/ShippingService.applyLogisticsFromTracking` (lines 436–451); `fulfillment/Shipment.applyLogisticsStatus` (lines 201–204).
- **Reproduction:** book a shipment; post a webhook `DELIVERED`; click "Sync tracking". Then add a manual `BOOKED` event dated 2020.
- **Expected:** status follows the latest event by event time and never leaves `DELIVERED`.
- **Actual:** `DELIVERED → IN_TRANSIT` after the sync, then `BOOKED` after the back-dated manual event.
- **Missing test:** out-of-order and back-dated events.
- **Fix:** derive the status from the event with the greatest `eventAt`, and treat `DELIVERED`, `RETURN_TO_ORIGIN` and `CANCELLED` as terminal.

#### F-30 — A cancelled booking cannot be re-booked, and the UI reports success
- **Status:** REPRODUCED (`t2.py`).
- **Reference:** `ShippingService.book` (lines 80–85) and `requireBookable` (lines 453–458); `frontend/.../shipping/shipment-detail.ts` line 82 always sends the key `ui-book-<shipmentId>`.
- **Reproduction:** book, cancel the booking, book again.
- **Expected:** a new booking, or a clear refusal.
- **Actual:** with the UI key the call returns **200** and the shipment is still `CANCELLED` (the earlier success is replayed). With a fresh key it returns `409 … not eligible for booking in status CANCELLED`. A dispatched parcel whose booking was cancelled can never get another courier.
- **Missing test:** book → cancel → book.
- **Fix:** allow booking from `CANCELLED`; make the replay check also require that the shipment is currently `BOOKED`; generate a new key per attempt in the UI.

#### F-31 — A failed courier booking leaves no trace
- **Status:** CONFIRMED BY CODE (the mock courier cannot fail, so this was not executed).
- **Reference:** `ShippingService.book` (lines 130–144): the method is `@Transactional`, sets `FAILED`, saves the audit row and then throws, which rolls both back.
- **Expected:** the shipment shows `FAILED` with the error, and the provider request is recorded.
- **Actual (by code):** the shipment stays in its previous state with no error and no audit row; the `FAILED` branches in `cancelBooking` and `requireBookable` can never be reached.
- **Missing test:** a courier provider stub that fails.
- **Fix:** persist the failure in a separate transaction (`REQUIRES_NEW`) or return a failure response instead of throwing; move the external call outside the main transaction.

### Marketplace

#### F-32 — Failed order imports leave no sync record, no health change and no exception
- **Status:** REPRODUCED (`t6.py`).
- **Reference:** `marketplace/MarketplaceOrderIngestionService.importOrder` (lines 52–107, `@Transactional`); `MarketplaceSyncService.complete` (line 113) — its own comment notes that transactional callers still roll back.
- **Reproduction:** import a MOCK order whose SKU is not mapped → 422.
- **Expected:** a `FAILED` sync operation with an attempt, connection health `FAILING`, and an exception record.
- **Actual:** zero sync operations, health still `UNKNOWN`, zero exceptions. The same applies to `pushInventory`, `pushFulfillment` and `pushShipment`.
- **Missing test:** `unmappedExternalSkuFailsWithoutCreatingOrder` asserts only that no order exists; assert the failure record too.
- **Fix:** remove `@Transactional` from the orchestration methods (as the Myntra service does) or record failures in a `REQUIRES_NEW` transaction.

#### F-33 — Failed inbound events are not stored, so replay can never be used
- **Status:** REPRODUCED (`t6.py`).
- **Reference:** `MarketplaceInboundEventService.ingestMockEvent` (lines 79–88) and `processExisting` (lines 169–208).
- **Reproduction:** post an `ORDER_CREATED` event for an unknown external order → 404.
- **Expected:** the event stored as `FAILED` and available for replay.
- **Actual:** no event is stored (the insert is rolled back with the failure).
- **Missing test:** failing event followed by replay.
- **Fix:** store the event in its own transaction before processing.

#### F-34 — `ORDER_UPDATED` events are marked SUCCEEDED but change nothing
- **Status:** REPRODUCED (`t6.py`).
- **Reference:** `MarketplaceInboundEventService.processExisting` (lines 173–198) calls `ingestNormalized`, which returns the existing order unchanged (lines 109–117 of the ingestion service).
- **Reproduction:** import an order, change it at the marketplace (quantity 1 → 5, new customer name), send `ORDER_UPDATED`.
- **Expected:** the order updated, or the event flagged for manual action.
- **Actual:** event `SUCCEEDED`; the order still has quantity 1 and the old name. Marketplace-side cancellations and address changes are lost silently.
- **Missing test:** update event after import.
- **Fix:** implement the update, or mark such events `FAILED`/`RECEIVED` and raise an exception record.

#### F-35 — The exceptions queue is never filled
- **Status:** REPRODUCED for the backend (`t4.py`, `t6.py`); CONFIRMED BY CODE for the UI.
- **Reference:** `orderops/OrderExceptionService.create` is called only by `OrderOpsController.createException`; `frontend/.../orders/order-ops.service.ts` has list and resolve calls but no create.
- **Expected:** unmapped SKUs, failed syncs and stock shortages create exceptions (the enum lists these types).
- **Actual:** after failed imports the list is empty. The Exceptions page can show data only if someone calls the API by hand.
- **Missing test:** an import failure producing an exception.
- **Fix:** create exceptions from the failure paths in F-32 to F-34 and from failed bulk confirmations.

#### F-36 — Myntra accept/reject/cancel/ready-to-dispatch are not connected to internal orders
- **Status:** CONFIRMED BY CODE.
- **Reference:** `MyntraOperationsService` `acceptOrder`, `rejectOrder`, `cancelItems`, `readyToDispatch` (lines 305–350) only call Myntra; `FulfillmentService.dispatch` never calls Myntra.
- **Expected:** accepting reserves stock; a Myntra cancellation cancels the linked order; dispatch reports ready-to-dispatch.
- **Actual:** each side must be operated by hand, so stock can be promised twice and a cancelled Myntra order can still be shipped.
- **Missing test:** a linked order whose state follows the Myntra call.
- **Fix:** at minimum, warn in the UI when a linked order's internal state disagrees with the Myntra action; longer term, drive both from one action.

#### F-37 — A sync operation left in PROCESSING can never be retried
- **Status:** SUSPECTED.
- **Reference:** `MarketplaceSyncService.begin` (lines 83–85) throws `409 Sync operation is already processing`; nothing ever times out or resets a `PROCESSING` row. Myntra lifecycle calls use deterministic keys (`MyntraOperationsService.idempotencyKey`, lines 727–739).
- **Trigger:** the process stops, or the commit in `complete` fails, between `begin` and `complete`.
- **Expected:** stale `PROCESSING` operations become retryable after a timeout.
- **Actual (by code):** that exact request (for example "accept order X with these lines") returns 409 forever.
- **Missing test:** begin without complete, then retry.
- **Fix:** treat `PROCESSING` older than a timeout as failed and start a new attempt.

### Batches and picklists

#### F-38 — Picklists include cancelled, already dispatched and unconfirmed orders
- **Status:** REPRODUCED (`t4.py`).
- **Reference:** `orderops/FulfillmentBatchService.picklist` (lines 221–262) sums every line of every member order; `enroll` (lines 139–169) accepts any status except `CANCELLED`.
- **Reproduction:** add a `NEW` order (2 units), a confirmed order (3 units) and a confirmed order (1 unit) to a batch. Cancel the 3-unit order; fully dispatch the 1-unit order; open the picklist.
- **Expected:** 0 units to pick for the cancelled and dispatched orders; unconfirmed orders excluded.
- **Actual:** the picklist asks for **6 units across 3 orders**, with pick status `PENDING` (hard-coded on line 250).
- **Missing test:** picklist after cancellation and dispatch.
- **Fix:** include only `CONFIRMED`/`PROCESSING`/`PARTIALLY_FULFILLED` orders and subtract dispatched quantity; restrict enrolment to confirmed orders.

#### F-39 — The "Printable picklist" link returns 401
- **Status:** REPRODUCED at HTTP level (`t4.py`); UI wiring CONFIRMED BY CODE.
- **Reference:** `frontend/.../orders/batch-detail.html` line 37 (`<a [href]="url" target="_blank">`); `order-ops.service.ts` `picklistHtmlUrl` (line 75). The access token lives only in memory and the refresh cookie is scoped to `/api/auth`.
- **Reproduction:** request `/api/order-ops/batches/{id}/picklist.html` without an `Authorization` header (what a browser link does).
- **Expected:** the printable page.
- **Actual:** `401 {"error":"Authentication required"}`. With the header the endpoint works.
- **Missing test:** there is no spec for `batch-detail`.
- **Fix:** fetch the HTML with `HttpClient` as a blob and open an object URL, as label and workbook downloads already do.

### Frontend session handling

#### F-40 — Parallel 401 responses each start their own token refresh
- **Status:** SUSPECTED (frontend not executed).
- **Reference:** `frontend/src/app/core/auth.interceptor.ts` calls `auth.refresh()` per failed request; only `restoreSession()` in `auth.service.ts` shares a single promise.
- **Trigger:** a page fires several requests after the 15-minute access token expires.
- **Expected:** one refresh shared by all waiting requests.
- **Actual (by code):** each request refreshes. If they overlap exactly, several refresh tokens are minted (F-18). If one arrives after the rotation, it gets 401, `clear()` runs and the user is logged out.
- **Missing test:** there is no spec for the interceptor or `AuthService`.
- **Fix:** share one in-flight refresh promise in `AuthService.refresh()`.

---

## 5. P3 findings

| ID | Finding and reference | Reproduction → actual result | Expected | Missing test | Recommended fix | Status |
|---|---|---|---|---|---|---|
| F-41 | Return can be completed with units not accounted for. `ReturnService.complete` (430–446); `ReturnQuantities.isFullyInspected` is never used. | Receive 2, inspect accepted 0 / rejected 0, complete → `COMPLETED`. | Completion requires accepted + rejected = received. | Complete with partial inspection. | Use `isFullyInspected` in `complete`. | REPRODUCED (`t3.py`) |
| F-42 | Return receipt accepts the same item twice. `ReturnService.receive` (301) compares list sizes only. | Two-item return; send item 1 twice → `RECEIVED`, item 2 received 0. | 400. | Duplicate item ids. | Compare the set of ids. | REPRODUCED (`t10.py`) |
| F-43 | RTO allowed for a shipment whose tracking says `DELIVERED`. `ReturnService.createRto`. | Mark delivered, create RTO → 201. | Refuse or warn. | RTO after delivery. | Check shipment status; offer a customer return instead. | REPRODUCED (`t10.py`) |
| F-44 | Booking idempotency key is not tied to the shipment. `ShippingService.book` (80–85). | Book shipment A with key `same-key`; book B with the same key → 200, B stays `NOT_BOOKED`. | 409 or a real booking. | Key reuse across shipments. | Include the shipment id in the lookup. | REPRODUCED (`t2.py`) |
| F-45 | Booking can be cancelled after delivery; tracking sync on a cancelled booking changes its status. `ShippingService.cancelBooking` (210–243), `syncTracking` (345–369). | Cancel a delivered shipment → `CANCELLED`. Sync a cancelled booking → `IN_TRANSIT`. | Both refused. | Cancel after delivery; sync after cancel. | Check logistics status in `cancelBooking`; require `BOOKED` in `syncTracking`. | REPRODUCED (`t2.py`) |
| F-46 | Every "Generate label" click stores another label. `ShippingService.generateLabel` (246–298). | Two clicks → two labels. | Reuse the existing label or mark it superseded. | Repeat generation. | Return the latest label unless a regenerate flag is sent. | REPRODUCED (`t2.py`) |
| F-47 | Batch lifecycle has no checks. `FulfillmentBatchService.complete` (199–208). | Complete an empty `OPEN` batch → `COMPLETED`. Complete a batch whose orders are unfulfilled or cancelled → `COMPLETED`. | Refuse, or warn with counts. | Complete with open orders. | Require at least one order and report unfulfilled members. | REPRODUCED (`t4.py`) |
| F-48 | Order timeline: duplicate events and invalid JSON. `OrderService.bulkAction` (480–484) plus `FulfillmentBatchService.enroll` (165); `OrderActivityService.escape` (79–84). | Bulk add to batch → two `ORDER_ADDED_TO_BATCH` events. Cancel with a multi-line reason → `metadataJson` is not valid JSON. | One event; valid JSON. | Timeline after bulk add; reason with control characters. | Drop the extra `recordActivity`; serialise with the JSON mapper. | REPRODUCED (`t4.py`) |
| F-49 | Fulfillment list: warehouse filter applied after paging. `FulfillmentService.list` (58–80). | Filter by a warehouse with no fulfillments → 0 items but `totalItems: 10`, `totalPages: 2`. | Totals match the filter. | Filtered paging. | Move the filter into the query. | REPRODUCED (`t9.py`) |
| F-50 | SKUs of an archived product stay active and orderable. `ProductService.archiveProduct` (83–88). | Archive the product, create an order for its SKU → 201. | Archive cascades or ordering is blocked. | Order after product archive. | Archive the SKUs too, or check the product in `requireActiveSku`. | REPRODUCED (`t9.py`) |
| F-51 | Manual orders accepted on inactive channel connections. `OrderService.createInternal` (176). | Deactivate the channel, create an order → 201. | 409. | Order on an inactive channel. | Require an active connection for manual orders. | REPRODUCED (`t6.py`) |
| F-52 | Stock movements: no duplicate protection and loose number handling. `InventoryService.applyOnHand`; `InventoryDtos.StockMoveRequest`. | Same receipt with the same `referenceId` twice → stock doubled. Quantity `1.9` → accepted as 1. Quantity 2147483647 → "On-hand quantity cannot be negative". | Duplicate refused or warned; non-integers rejected; clear overflow message. | Duplicate reference; fractional quantity; overflow. | Optional idempotency key per movement; disable float-to-int coercion; add `@Max`. | REPRODUCED (`t5.py`) |
| F-53 | Bulk export CSV is not escaped. `OrderService.bulkAction` (485–492). | External order id `=HYPERLINK("http://x"),evil` appears raw and shifts columns. | Quoted fields; formula characters neutralised. | Export with commas, quotes and `=`. | Quote and escape each field. | REPRODUCED (`t9.py`) |
| F-54 | Myntra bookkeeping inaccuracies. `MyntraPacketRef.advance` (110–116); `MyntraOperationsService.getPacket` (369–376) and `idempotencyKey` (727–739). | Packet `READY_TO_SHIP` becomes `FETCHED` after a plain "get packet". Failed operations show `RETRY_SCHEDULED`, but there is no scheduler. Accept with an explicit `eventTime` is sent to Myntra again (3 requests → 2 upstream calls). | Status never regresses; status names match behaviour; idempotency ignores the timestamp. | Each case. | Only advance forward; rename the status or add a retry job; exclude `eventTime` from the key. | REPRODUCED (`t8.py`) |
| F-55 | Minor tenant-boundary gaps. `OrderExceptionService.create` (36–51); `FulfillmentBatchService.removeOrder` (171–183); `FulfillmentService.dispatch` (357–360). | Exception created with another tenant's `channelConnectionId` → stored. Remove another tenant's order id from own batch → 200 and an activity row with the foreign id. Dispatch another tenant's dispatched package → 409 instead of 404. | 404 in each case. | Each case. | Validate ownership before use; check the tenant before `existsByPackageId`. | REPRODUCED (`t4.py`) |
| F-56 | MEMBER role can perform destructive operations (decision needed). No `@PreAuthorize` on inventory, warehouse, product or order endpoints. | A MEMBER wrote off 50 units, deactivated a warehouse and bulk-cancelled an order. | Owner decision: restrict or accept. | Role matrix per endpoint. | Add role checks where the owner wants them. | REPRODUCED (`t4.py`) |
| F-57 | Tag Loop job lock has no effect; `EXCLUDED` and `FAILED` are unreachable. `TagLoopWorkflowService.acquireLock`/`releaseLock` (651–670) run inside the same transaction; `TagLoopRow.exclude` and `TagLoopJob.markFailed` are never called. | By code: the lock is set and cleared before commit, so no other request can see it. Users cannot exclude an eligible row. | Real mutual exclusion; a way to exclude rows. | Parallel assign/complete. | Lock with a conditional update in its own transaction or `SELECT … FOR UPDATE`; add `@Version`; add an exclude action. | CONFIRMED BY CODE |
| F-58 | A Tag Loop value already reserved is flagged only as a warning at assignment and fails at the last step. `TagLoopWorkflowService.assign` (328–335) and `complete` (538–545). | Assign `MP0500` (reserved earlier) → 200, row `ASSIGNED`; generate; complete → `409 Tag Loop already reserved`. | Refuse at assignment, or keep the warning visible and block generate. | Reuse of a reserved value. | Reject reserved values in `assign`. | REPRODUCED (`t7.py`) |

**Not reproduced**

- Three simultaneous "create fulfillment" calls for one order (10 orders) never produced a duplicate fulfillment. The code has no explicit guard, so treat it as untested rather than safe.

---

## 6. Test coverage assessment

**Backend**

- Most modules have one large "flow" test that walks the happy path once and checks tenant isolation. Examples: `FulfillmentFlowTest` (1 test), `OrderFlowTest` (1), `InventoryFlowTest` (1), `TagLoopFlowTest` (1), `OrderOpsFlowTest` (1).
- These tests verify real behaviour through HTTP and the database, which is good, but they do not explore second attempts, partial quantities, failures or state changes after completion.
- One test encodes a questionable rule: `OrderServiceTest.holdsThenConfirms` asserts that a held order can be confirmed (F-22).
- Only one test uses concurrency (inventory reservation).

**Frontend**

- 172 `it()` cases across 48 spec files, mostly render-and-click checks with mocked services.
- No specs for: `auth.interceptor`, `auth.service`, `register`, `home`, `batch-list`, `batch-detail`, `exception-list`, `courier-config-form`, `courier-config-list`.
- The order form spec does not check that the previewed total equals what the backend stores.

**Gaps that let the P1/P2 defects through**

| Area | Missing cases |
|---|---|
| Platform | Authenticated 404/405/500 responses; interceptor behaviour on non-auth errors |
| Orders | Totals with line discount and tax; confirm while on hold; concurrent transitions; cancel with open fulfillment |
| Fulfillment | Package without reference; second fulfillment; short pick then remainder; cancel fulfillment |
| Bulk operations | Assign warehouse after confirmation; picklist after cancel or dispatch |
| Inventory | Parallel first receipt; manual release of an order reservation; movements for archived SKUs |
| Returns | Parallel inspect; re-inspect after restock; duplicate RTO per shipment; partial inspection at completion |
| Shipping | Booking failure; re-book after cancel; out-of-order tracking; key reuse |
| Marketplace | Failure records; event replay; update events; cross-tenant mock ids |
| Tag Loops | Re-import; invalid overrides; numeric cells; re-assign then download; mismatch then complete; re-upload after completion; files between 1 and 5 MB |
| Identity | Concurrent refresh; reuse detection; login throttling |

---

## 7. Prioritised manual testing checklist for the application owner

Run these in a test environment with two browser sessions (one OWNER, one MEMBER) and, for isolation checks, a second company.

**Priority 1 — stock, money and core flow (do first)**

1. **Package without reference.** Pick an order fully, leave "Package reference" blank and click create. Expect a package; today expect an error (F-02).
2. **Split shipment.** Confirm an order for 4, fulfil 2, then try to fulfil the other 2 (F-03).
3. **Short pick.** Order 5, pick 3, dispatch. Check the order status, the reserved quantity, and whether the remaining 2 can be fulfilled (F-04).
4. **Assign warehouse after confirmation.** Confirm an order, bulk-assign another warehouse, then try to dispatch. Compare reserved stock in both warehouses (F-05).
5. **Order totals.** Create an order with a line discount and line tax. Compare the form preview, the saved total and the sum of the lines (F-06).
6. **Return inspection double submit.** Open the same received return in two tabs and submit a restock inspection in both. Check on-hand and the stock movements (F-07).
7. **Confirm versus cancel.** Two users act on the same new order at the same moment (one confirms, one cancels). Check the final status, the history and reserved stock (F-08).
8. **Error messages.** Open a URL that does not exist under `/api` while logged in, and trigger item 1. Note whether you see "Authentication required" (F-01).

**Priority 2 — Tag Loops (Excel workflow)**

9. Import a real Export Pack Log from the Myntra portal. Check that every Pack Log ID appears exactly as in Excel, especially long numeric ones (F-10).
10. Complete a job, then upload a file in the re-upload step again. Check whether the job reopens and whether you can assign and complete it a second time (F-09).
11. Re-upload a deliberately changed workbook and then press "Mark complete" (F-11).
12. Assign from one start value, generate, change the start value, assign again, and download without regenerating. Check the values in the file and on screen (F-13, F-14).
13. Import a source file, then import a corrected file into the same job (F-12).
14. Clear one Tag Loop cell to spaces, or paste a very long value, and assign (F-15).
15. Upload a workbook between 1 MB and 5 MB (F-16).
16. Start a new job that reuses a number from a completed job; note at which step you are stopped (F-58).

**Priority 3 — orders, fulfillment and returns**

17. Put an order on hold and confirm it without releasing the hold (F-22).
18. Cancel an order that is already picked and packed; check the fulfillment list (F-23).
19. On the Reservations page, release a reservation using an order's id as the reference; then try to dispatch that order (F-24).
20. Ship one order line in two packages; raise an RTO for the first shipment twice, then for the second (F-28).
21. Inspect a return as restock, then inspect it again as damaged; check stock (F-27).
22. Complete a return where received quantity is neither accepted nor rejected (F-41).
23. Archive a SKU that has stock and a shipped order; try to restock a return and to write off the stock (F-26).

**Priority 4 — shipping**

24. Book, cancel the booking, book again; check the message and the booking status (F-30).
25. Mark a shipment delivered (webhook or manual event), then click "Sync tracking"; add a back-dated manual event (F-29).
26. Click "Generate label" twice (F-46).
27. Cancel the booking of a delivered shipment (F-45).

**Priority 5 — marketplace and Myntra**

28. Import a marketplace order with an unmapped SKU; check sync operations, connection health and the Exceptions page (F-32, F-35).
29. Send an "order updated" event after changing the order at the marketplace; check the internal order (F-34).
30. With two companies on MOCK channels, try to import an external order id seeded by the other company (F-17).
31. On a Mockify connection without a callback key, post a callback twice from outside; check the inbound events (F-21).
32. Save Myntra credentials with a base URL pointing at an internal address; confirm whether it is refused (F-20).
33. Accept a Myntra order; check whether the linked internal order and stock changed (F-36).
34. Fetch a packet after marking it ready to ship; check its status (F-54).

**Priority 6 — batches, picklists and permissions**

35. Build a batch with a new order, a confirmed order you then cancel, and an order you fully dispatch; open the picklist and compare quantities (F-38).
36. Click "Printable picklist" (F-39).
37. Complete an empty batch and a batch with unfulfilled orders (F-47).
38. As a MEMBER: adjust stock out, deactivate a warehouse, archive a product, bulk-cancel orders. Decide whether each should be allowed (F-56).
39. Leave the app idle for more than 15 minutes, then open a page that loads several lists; note whether you are logged out (F-40).
40. Enter a wrong password 25 times; check for any lockout (F-19).

---

## 8. Housekeeping

- Nothing in the repository was changed; `git status` was clean after the audit.
- The temporary backend process, the `kainazi-audit-mysql` container and the temporary build directory were removed. The `mysql:8.4` Docker image that was pulled remains on the machine.
