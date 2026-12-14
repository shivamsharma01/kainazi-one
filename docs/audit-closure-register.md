# Kainazi One — Audit Closure Register

## Executive summary

Reconciled for Assignment AD (2026-12-14). Counts are derived from the finding rows in §§4–6 (parsed), not from older narrative estimates. Stability classifications live in [docs/stability-gate-decision.md](stability-gate-decision.md); this register keeps the original audit status vocabulary.

### 1. Overall audit closure

| Metric | Value |
|---|---|
| Audit rows | **123** (Opus 30 + Fable 58 + Astra 35) |
| Distinct findings (excl. A-26..A-35 mapping rows) | **113** |
| Unresolved Opus P0 | **0** |
| Unresolved Opus/Fable P1 OPEN | **0** |
| Rows still OPEN | **0** |
| Rows PRODUCT_DECISION_REQUIRED | **1** (F-22) |
| Rows DEFERRED | **5** |
| Application revision (AC evidence) | `ad973a0` |
| Stability gate | `PASS_WITH_DOCUMENTED_LIMITATIONS` — see [stability-gate-decision.md](stability-gate-decision.md) |

Automated suites green ≠ seller acceptance. MOCK / Mockify ≠ production Myntra. JSDOM ≠ browser verification.

### 2. Fixed and verified (`FIXED_AND_VERIFIED`)

**72** rows (distinct **72** among non-mapping rows in the FAV set): includes Z/AA/AB closures (e.g. P3-2, F-48, A-15, A-16, A-23–A-25, A-05, A-06) plus earlier verified work. Prior summary “OPEN” IDs P3-2 / F-48 / A-15 / A-23 are **FAV** in the finding tables.

### 3. Fixed but not fully verified (`FIXED_NOT_FULLY_VERIFIED`)

**23** rows (distinct **21** excl. overlapping top-ten maps): thin or non-browser coverage — F-10 Excel edges; F-39 / A-07 / A-32 print & documents; A-01–A-04, A-09–A-10, A-12–A-13, A-19–A-20, A-22 and related maps. Not stability blockers per AD.

### 4. Partially fixed (`PARTIALLY_FIXED`)

**22** rows (distinct **14** excl. A-27..A-35 maps that inherit sub-parts): P2-2 / F-24 (release guarded; reserve not), P2-7 throttle limits, F-21/F-34/F-35/F-36 marketplace gaps, F-52/F-57, A-08/A-11/A-14/A-17/A-18/A-21 and top-ten partials.

### 5. Still open (`OPEN`)

**0** rows. (Earlier summary listed P3-2, F-48, A-15, A-23 as OPEN; those rows are FIXED_AND_VERIFIED after AA/AB.)

### 6. Owner / product decisions

Status `PRODUCT_DECISION_REQUIRED`: **F-22** only. Additional owner calls that gate engineering closure of non-OPEN rows: **F-52**, **F-36**, **P2-11**, **A-14 / A-17**, and whether a third “approver” role is needed beyond the Q matrix (see §8). **F-04 / P1-3 / F-56 / P2-6** were decided in Assignment Q. **P3-8** decided in Assignment V (refuse warehouse deactivate while stock/reservations/open fulfillment remain; keep active-warehouse requirement for restock/inspect).

### 7. Deferred items

**P2-11**, **P3-6**, **P3-7**, **P3-9a**, **P3-9b** (documented single-instance constraint, schema hygiene, style/size).

### 8. Pilot blockers

Not P0 security defects. Operational / process blockers for a moderated pilot:

1. **No seller walkthrough sign-off** (all UX and seller-day claims remain automated/MOCK).
2. **P2-11** — must explicitly accept single-replica + local file storage for the pilot topology.
3. *(Assignment T closed F-38 / P3-4 / F-47; Assignment U closed F-15 in code + tests — still need seller packing-station / Tag Loop walkthrough.)*

### 9. Production launch blockers

1. **F-21** — Myntra callbacks authenticated/deduped but never applied as order/cancel/return actions.
2. **F-36** — RTD / `cancelItems` / dispatch remain intentionally unlinked; not production-Myntra validated.
3. **Real courier + labels** — providers remain MANUAL/MOCK; TX boundaries for cancel/label/tracking are in code but unproven against live couriers.
5. **Production / approved-sandbox Myntra** — no live partner validation (MOCK/Mockify/local test server only).
6. **Multi-replica** — P2-11 must be redesign or formally waived before HA deploy.

These block **production launch**, not the AD application-stability gate.

### 10. Real-world validation still required

Production or approved-sandbox Myntra; real courier + printers; physical tag-roll vs workbook; browser / keyboard / screen-reader at 1440/768/390; moderated seller acceptance (`docs/seller-workflow-validation.md` §10).

---

## 1. Scope, baseline and method

| Item | Value |
|---|---|
| Audited baseline commit | `a6d3fcb` ("Allow tracking a local videos directory") — the commit all three audits were written against |
| Verification target (Assignment Y) | Assignment X committed HEAD + uncommitted Assignment Y code/tests. |
| Commits after Q/R baseline | `2806ecc` (S); `790aa22` (T); `8e92dd3` (U Tag Loop overrides). |
| Source audits (unchanged) | `docs/kainazi-one-engineering-audit.md` (Opus), `docs/kainazi-one-qa-audit.md` (Fable), `docs/kainazi-one-ux-audit.md` (Astra) |
| Method | Independent re-read of finding rows vs current code/tests after A–R; Assignment Q/R claims re-checked in implementation (not from completion narratives). Original audit files not modified. |
| What "verified" means | An automated test at HEAD asserts the behaviour (see suite results below). It does **not** mean a seller accepted it, a browser run, or production Myntra/courier proof. |

### Caveats about evidence

- Backend (Assignment S, 2026-12-13): `./mvnw test package` → see §10 suite results (Testcontainers MySQL 8.4, Flyway through **V19**).
- Frontend (Assignment S): `npx ng test --watch=false` → **53 files / 215 tests passed**; `npx ng build --configuration=production` → **SUCCESS** (`frontend/dist/kainazi-one`).
- `SellerWorkflowValidationTest` is committed at HEAD and runs on the MOCK channel only. It is not evidence about production Myntra.
- The three original audit files are committed under `docs/` for reference and were not modified by Assignments N–S.
- **Committed vs working tree:** HEAD is Assignment W (`1f96fc4`). Assignment X code, tests, and docs are in the **working tree** and are not committed.

### Status vocabulary

| Status | Meaning |
|---|---|
| `FIXED_AND_VERIFIED` | Code change present at HEAD **and** a dedicated automated test asserts the corrected behaviour (including the concurrency case where that was the defect). |
| `FIXED_NOT_FULLY_VERIFIED` | Code looks fixed, but tests are thin, miss a sub-case, or the claim depends on browser / human verification that was not done. |
| `PARTIALLY_FIXED` | Part of the finding was addressed; a named part is still broken or missing. |
| `OPEN` | Not addressed at HEAD (or only cosmetically). |
| `PRODUCT_DECISION_REQUIRED` | Behaviour is deliberate or ambiguous; the owner must decide before engineering closes it. |
| `DEFERRED` | Consciously postponed (documented constraint, style or defence-in-depth item). |
| `NOT_APPLICABLE` | Finding no longer applies. None at this time. |

Severity column: Opus uses P0–P3 as written in the audit. Fable uses P1 (F-01..F-10), P2 (F-11..F-40) and P3 (F-41..F-58) by position in the audit's tables. Astra's audit has no IDs: **A-01..A-25 are numbered here in document order (the audit's own 01..25)**, and **A-26..A-35 are the audit's "10 highest-value improvements" in rank order** (rank 1 = A-26 … rank 10 = A-35). Astra severity is the audit's "High" / "Medium" wording; the audit does not use P-levels, so none of Astra's rows is counted as P0/P1. Opus's P3-9 is a bullet list in the audit, split here into P3-9a..d for tracking (the audit gave them no IDs).

---

## 2. Summary counts

Counts recalculated from the finding-row Status column in §§4–6 at Assignment S.

### 2.1 By audit source and status

Rows counted: **123** (Opus 30, Fable 58, Astra 35). Astra's 10 top-ten rows are mapping rows onto A-01..A-25, so the number of *distinct* findings is **113**.

| Source | Rows | FIXED_AND_VERIFIED | FIXED_NOT_FULLY_VERIFIED | PARTIALLY_FIXED | OPEN | PRODUCT_DECISION_REQUIRED | DEFERRED | NOT_APPLICABLE |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Opus / engineering (P0-1..P3-9d) | 30 | 23 | 0 | 2 | 0 | 0 | 5 | 0 |
| Fable / QA (F-01..F-58) | 58 | 42 | 9 | 6 | 0 | 1 | 0 | 0 |
| Astra / UX A-01..A-25 | 25 | 7 | 12 | 6 | 0 | 0 | 0 | 0 |
| Astra / UX top-10 mapping A-26..A-35 | 10 | 0 | 2 | 8 | 0 | 0 | 0 | 0 |
| **Total rows** | **123** | **72** | **23** | **22** | **0** | **1** | **5** | **0** |
| **Total distinct (excl. A-26..A-35)** | **113** | **72** | **21** | **14** | **0** | **1** | **5** | **0** |

### 2.2 Opus by severity

| Severity | Rows | FIXED_AND_VERIFIED | FIXED_NOT_FULLY_VERIFIED | PARTIALLY_FIXED | OPEN | PRODUCT_DECISION_REQUIRED | DEFERRED |
|---|---:|---:|---:|---:|---:|---:|---:|
| P0 | 2 | 2 | 0 | 0 | 0 | 0 | 0 |
| P1 | 4 | 4 | 0 | 0 | 0 | 0 | 0 |
| P2 | 12 | 9 | 0 | 2 | 0 | 0 | 1 |
| P3 (incl. P3-9a..d) | 12 | 8 | 0 | 0 | 0 | 0 | 4 |
| **Total** | **30** | **23** | **0** | **2** | **0** | **0** | **5** |

### 2.3 Fable by severity band

| Band | Rows | FIXED_AND_VERIFIED | FIXED_NOT_FULLY_VERIFIED | PARTIALLY_FIXED | OPEN | PRODUCT_DECISION_REQUIRED |
|---|---:|---:|---:|---:|---:|---:|
| P1 (F-01..F-10) | 10 | 9 | 1 | 0 | 0 | 0 |
| P2 (F-11..F-40) | 30 | 20 | 5 | 4 | 0 | 1 |
| P3 (F-41..F-58) | 18 | 13 | 3 | 2 | 0 | 0 |
| **Total** | **58** | **42** | **9** | **6** | **0** | **1** |

### 2.4 Astra by priority

| Priority | Rows | FIXED_AND_VERIFIED | FIXED_NOT_FULLY_VERIFIED | PARTIALLY_FIXED | OPEN |
|---|---:|---:|---:|---:|---:|
| High (A-01..A-13, A-19..A-21, A-26..A-35) | 26 | 2 | 13 | 11 | 0 |
| Medium (A-14..A-18, A-22..A-25) | 9 | 5 | 1 | 3 | 0 |
| **Total** | **35** | **7** | **14** | **14** | **0** |

---

## 3. Cross-audit reading notes

- **The three audits overlap.** Same defect, different IDs: P1-2 ≈ F-05; P1-1 ≈ F-07 / F-08; P1-3 ≈ F-23 (and F-04 for the "no standalone fulfillment cancel" half); P1-4 ≈ F-37; P2-2 ≈ F-24; P2-3 ≈ F-25; P2-6 ≈ F-56; P3-3 ≈ F-57; P3-8 ≈ F-26; P3-9c ≈ F-53; P2-1 ≈ F-31 / F-32 / F-33; F-39 ≈ A-07 ≈ A-32. Statuses assessed per audit; P1-3 and F-04 are `FIXED_AND_VERIFIED` after Assignment Q; F-39 / A-07 / A-32 are `FIXED_NOT_FULLY_VERIFIED` after Assignment R (JSDOM/HTTP only).
- **Fix strategy differs from audit proposals.** Opus proposed `@Version` on many aggregates; the repo instead uses `PESSIMISTIC_WRITE` on the order row and the return row. Only `SalesOrder` (V15) and `SalesReturn` (V17) gained `@Version`. `Fulfillment`, `FulfillmentItem`, `FulfillmentPackage`, `Shipment` have no `@Version`.
- **Assignment claims vs. HEAD.** Assignment N (`764102a`) committed F-02 / F-03 / F-06 / F-10. Assignment Q (`99b37ef`) committed F-04 / P1-3 / F-56 / P2-6 (+ Flyway V19). Assignment R (`755b9ca`) committed A-07 / A-08 (partial) / A-10 / A-12 / A-13 / A-32 / F-39. Assignment S re-verified these in code and tests; it did not change application code.
- **Every original finding ID is present** in §§4–6 (Opus P0-1..P3-9d, Fable F-01..F-58, Astra A-01..A-35). Cross-audit mapping rows A-26..A-35 are retained.

### 3.1 Assignment Q — independent verification at `99b37ef` / HEAD

| Claim | Result | Evidence |
|---|---|---|
| Short-pick clamps requested→picked and releases shortfall | **Verified** | `FulfillmentService.completePick` + `InventoryService.releaseQuantity`; `FulfillmentFlowTest`; `SellerWorkflowValidationTest` residual wave |
| Residual waves via `ensureReservedQuantity` | **Verified** | `FulfillmentService.create`; seller-day + cancel flow replacement wave |
| Zero-pick allowed (`requested_quantity >= 0`) | **Verified** | Flyway **V19**; `FulfillmentCancelFlowTest` zero-pick path; `FlywayMigrationFlowTest` asserts version 19 |
| Single-fulfillment cancel without cancelling the order | **Verified** | `POST /api/fulfillments/{id}/cancel`; packed undispatched cancel releases reservation, `onHand` unchanged |
| OWNER/MEMBER matrix | **Verified** | `docs/authorization-matrix.md`; `@PreAuthorize("hasRole('OWNER')")` on admin controllers; `RoleAuthorizationFlowTest` |

### 3.2 Assignment R — independent verification at `755b9ca`

| Claim | Result | Evidence |
|---|---|---|
| Authenticated printable picklist | **Verified (not packing-station verified)** | `batch-detail.printPicklist` HttpClient fetch + print window; print CSS in `FulfillmentBatchService.picklistHtml` |
| Myntra document download | **Verified (not printer verified)** | Authenticated blob download path in `myntra-detail` |
| Seller-facing SKU/warehouse/order-number search | **Partial** | Inventory + stock typeahead + batch order resolve done; reservations/order-form/batch-number list still thin (A-08) |
| Myntra environment identification | **Verified in code (tests thin)** | `GET …/integration-status`; dashboard UNVERIFIED path; Mockify tab gated. No dedicated `/integration-status` or UNVERIFIED fixture test; blank credentials form still defaults editor env to MOCKIFY |
| Button hierarchy / destructive presentation | **Verified in code (no CI assert)** | `_utilities.scss` secondary/danger specificity; Myntra `aria-current` |
| SLA urgency | **Verified in code (tests thin)** | Badge tones OVERDUE/DUE_SOON; relative labels on order list — not covered by status-badge/order-list specs |

Remaining after R: F-38 picklist quantities still wrong; A-08 incomplete; no browser/seller print walkthrough.

---

## 4. Opus / engineering audit (`docs/kainazi-one-engineering-audit.md`)

Paths below are under `backend/src/main/java/com/kainazi/one/` and tests under `backend/src/test/java/com/kainazi/one/` unless stated.

| Source | ID | Title | Severity | Module | Status | Evidence | Regression test | Remaining limitation / decision |
|---|---|---|---|---|---|---|---|---|
| Opus | P0-1 | Secret configuration fails open: known JWT and encryption keys are shipped as defaults | P0 | security / config | FIXED_AND_VERIFIED | `application.yml` now `${KAINAZI_JWT_SECRET:}` / `${KAINAZI_SECRETS_KEY:}` (blank → startup failure); dev values moved to `application-local.yml`; `SecuritySecretsValidator` (`@PostConstruct`) rejects blank, under 32 bytes, known dev defaults, control characters; `ProductionSafetyValidator` (`@Profile("prod")`); `JwtService` and `CredentialCipher` keep length guards | `SecuritySecretsValidatorTest`, `ProductionSafetyValidatorTest`, `JwtServiceTest`, `CredentialCipherTest` | `application.yml` still defaults DB user/password to `kainazi` and `useSSL=false`; `prod` profile overrides and validates these |
| Opus | P0-2 | Concurrent release or consume of the same reservation double-decrements `reserved_quantity` | P0 | inventory | FIXED_AND_VERIFIED | `InventoryService.releaseLocked` / `consumeReservation` lock balance then re-read reservation via `findActiveForUpdate` (`PESSIMISTIC_WRITE`), 409 if no longer ACTIVE; `releaseAllForReference` sorts by (sku, warehouse) | `InventoryConcurrencyFlowTest` (double release, double consume, release vs consume, crossed order; Testcontainers) | No reconciliation tool for already-corrupt production data (audit noted this) |
| Opus | P1-1 | Aggregates are not versioned or locked, so state-machine checks race (orders, fulfillments, returns) | P1 | order / fulfillment / returns | FIXED_AND_VERIFIED | Same locks/`@Version` as before; Assignment Z adds barrier-based MySQL concurrency coverage for confirm races, confirm↔cancel, multi-SKU confirm lock order, concurrent pick-complete, concurrent return inspect, and concurrent return complete/restock with persisted stock/state assertions | `OrderLifecycleConcurrencyFlowTest` (confirm/cancel/multi-SKU), `FulfillmentLifecycleConcurrencyFlowTest` (create/cancel/dispatch/pick-complete), `ReturnIntegrityTest.concurrentCompletionIsSafe` + `concurrentInspectionSerializesWithoutDoubleRestockPrep` | No `@Version` on fulfillments/items/packages/shipments/return items (order/return row locks + package lock remain the primary boundary). Pack-vs-pack shared-item race not separately tested beyond order-row serialization |
| Opus | P1-2 | `assignWarehouse` re-points lines of already-reserved orders, stranding stock and blocking dispatch | P1 | orderops / order | FIXED_AND_VERIFIED | `OrderService.assertWarehouseAssignable` / `assignWarehouse` allow only NEW/ON_HOLD, reject if active reservations or non-cancelled fulfillment exist; `preview` uses the assert path (no write); orderops calls `OrderService` | `OrderLifecycleConcurrencyFlowTest` (NEW reassign OK; CONFIRMED reassign rejected) | Audit's optional "release-then-reserve" path for confirmed orders not implemented (refused instead) |
| Opus | P1-3 | Fulfillments can never be cancelled, and order cancellation does not cascade | P1 | fulfillment / order | FIXED_AND_VERIFIED | Order-cancel cascade retained; Assignment Q adds `FulfillmentService.cancel` + `POST /api/fulfillments/{id}/cancel` (idempotent; 409 after any dispatched qty); releases undispicked reservation only; does not cancel the sales order | `FulfillmentCancelFlowTest`; cancel-vs-dispatch race in `FulfillmentLifecycleConcurrencyFlowTest` | Order stays `PROCESSING` / `PARTIALLY_FULFILLED` rather than reverting to `CONFIRMED` (no reverse transition) |
| Opus | P1-4 | Sync operations stuck in `PROCESSING` block their idempotency key permanently | P1 | marketplace | FIXED_AND_VERIFIED | V16 `processing_lease_expires_at` / `processing_owner`; `MarketplaceSyncTx.beginCommitted` (REQUIRES_NEW) fails an expired lease with `LEASE_EXPIRED` and lets the key claim a new attempt; live lease → 409; `expireAbandonedLease` | `MarketplaceReliabilityTest.abandonedLeaseRecoveryAndExclusiveOwnership` | `RETRY_SCHEDULED` status name still exists with no scheduler / `next_retry_at`; retry is explicit and an expired lease never auto-replays the external call (by design) |
| Opus | P2-1 | External I/O inside DB transactions, with failure bookkeeping rolled back | P2 | shipping / marketplace | FIXED_AND_VERIFIED | `ShippingService.book` / `cancelBooking` / `generateLabel` / `syncTracking` call providers outside the DB transaction; `ShippingBookingTx` REQUIRES_NEW commits pending/success/failure (including cancel/label/track audits and `bookingError`); marketplace sync/inbound TX unchanged | `ShippingReliabilityTest` (booking failure, cancel/label/track failure persists BOOKED + error, MockCourierProvider asserts no active TX); `MarketplaceReliabilityTest` | Providers remain MANUAL/MOCK. A cancel that succeeds at the courier then races with delivery can 409 on persist while the courier already cancelled. File label store is outside the DB TX; orphan files possible if metadata persist fails |
| Opus | P2-2 | Order reservations can be released or created through the generic inventory endpoints | P2 | inventory | PARTIALLY_FIXED | `InventoryService.release` → `assertManualReleaseAllowed` returns 409 when the reference UUID is an existing order in the tenant | `InventoryConcurrencyFlowTest` (generic release of an order reservation is 409, stock stays reserved) | `reserve()` has **no** equivalent guard (a member can pre-reserve under an order id so confirm fails "already reserved"); no `MANUAL:` prefix; endpoints have no role check |
| Opus | P2-3 | First-receipt race in `lockOrCreateBalance` cannot recover | P2 | inventory | FIXED_AND_VERIFIED | `InventoryBalanceInitializer.ensureExists` (REQUIRES_NEW, `insertIgnoreBalance`), then `findForUpdate` | `InventoryConcurrencyFlowTest` (4 concurrent first receipts; on-hand 12) | None |
| Opus | P2-4 | Lock ordering can deadlock multi-line operations | P2 | order / inventory | FIXED_AND_VERIFIED | `(skuId, warehouseId)` ascending via `InventoryLockKeys` in confirm/dispatch/fulfillment-cancel/return-inspect; order/return locked before inventory (fulfillment cancel now locks order before release); lock conflicts → generic 409 | `OrderLifecycleConcurrencyFlowTest.concurrentMultiSkuConfirmsWithOppositeLineOrderStayConsistent`; `FulfillmentLifecycleConcurrencyFlowTest.concurrentFulfillmentCancelAndOrderCancelShareOrderThenInventoryLockOrder`; `InventoryConcurrencyFlowTest` crossed reserve | Deadlock-freedom under extreme lock-wait timeouts is probabilistic; tests prove safe completion or controlled 409 without corrupt balances |
| Opus | P2-5 | Module boundaries are documented but bypassed | P2 | architecture | FIXED_AND_VERIFIED | Cross-module repository writes/reads routed through owning services (`OrderService`, `FulfillmentService`, `InventoryService`, `ChannelConnectionService`, `ReturnService`, `MarketplaceSyncService`). `CredentialCipher` → `crypto`; `LabelStorage` → `storage`. ArchUnit `ModuleBoundaryArchTest` forbids foreign `*Repository` use | `ModuleBoundaryArchTest` (production passes; fixture `IllegalOrderRepositoryBypass` fails the rule) | Entities such as `Shipment` may still be referenced across modules as types. `security` may use `identity` repositories |
| Opus | P2-6 | Authorization is coarse and lives only in controllers | P2 | security | FIXED_AND_VERIFIED | Product matrix adopted: OWNER-only admin (channels, credentials, couriers, users, tenant); MEMBER daily ops. Enforced via existing `@PreAuthorize("hasRole('OWNER')")` on admin controllers; documented in `docs/authorization-matrix.md` (linked from `ARCHITECTURE.md`) | `RoleAuthorizationFlowTest`; `SellerWorkflowValidationTest.ownerOnlyOperationsRejectMember…`; `AccountLifecycleFlowTest` | Write-off / warehouse deactivate remain MEMBER-allowed operational ops (explicit callouts in matrix) |
| Opus | P2-7 | Session and authentication hardening | P2 | identity | PARTIALLY_FIXED | Assignment P/P1: `AccountStatus.INACTIVE`; OWNER-only deactivate member/tenant (`@PreAuthorize`); login+refresh+JWT filter enforce ACTIVE; refresh revoked on offboard; MEMBER deactivate attempts forbidden | `AccountLifecycleFlowTest` (incl. MEMBER forbidden); `RefreshCookiesTest`; `RefreshTokenConcurrencyFlowTest`; `LoginThrottleFlowTest` | Throttle remains per-email only (no per-IP), in-memory; `/register` not throttled. OWNER/MEMBER product matrix decided in Q (F-56/P2-6) |
| Opus | P2-8 | Credential encryption design limits rotation | P2 | shipping / crypto | FIXED_AND_VERIFIED | Assignment P/P1: versioned ciphertext `v1:<keyId>:<base64(iv‖ct)>`; active + previous key decrypt; legacy readable; opt-in re-encrypt; **explicit `remaining` pending count** (`migrationComplete` = failed=0 and remaining=0); runbook documents high-entropy key contract + SHA-256 extract (not password KDF) | `CredentialCipherTest`; `CredentialReencryptionFlowTest` (incl. remaining-count verification) | AAD not added; algorithm stays AES-GCM implied by `v1`; SHA-256 extract retained for compatibility with ≥32-byte env secrets |
| Opus | P2-9 | Query efficiency: N+1 lookups on every list endpoint, plus a missing index | P2 | order / fulfillment / inventory | FIXED_AND_VERIFIED | Filters before paging; `PageSorts` id tie-breaker; V18 warehouse/tracking indexes; V20 `idx_inventory_reservations_tenant_ref_status`; Assignment Z batches orderops enrichment (`firstWarehouseIdsForOrders`, `WarehouseService.findNames`, `latestFulfillmentStatuses`, `internalNumbersForOrders`) | `FulfillmentFlowTest` (warehouse filter), `OrderOpsFlowTest`, `FlywayMigrationFlowTest` (V20) | No automated query-count assertion; some detail endpoints still load full graphs by design. Remaining list paths should be reviewed before claiming zero N+1 globally |
| Opus | P2-10 | No application logging or correlation | P2 | web / observability | FIXED_AND_VERIFIED | `RequestIdFilter` MDC `requestId` + clear after request; JWT filter adds `tenantId`/`userId`; console pattern includes MDC keys; shipping/marketplace sync/inbound failure lifecycle logs (no secrets/payloads) | `RequestIdMdcFlowTest` (unauthenticated + authenticated MDC cleanup); `ErrorContractFlowTest` | `OrderService.bulkAction` still maps unexpected errors to per-item "Unexpected error" without a dedicated log line; success-path logging kept intentionally quiet |
| Opus | P2-11 | Single-instance assumptions | P2 | ops | DEFERRED | `docs/operations.md` "Single-instance assumptions" lists `LoginAttemptGuard`, `MyntraRateLimiter`, `MyntraTokenManager`, local file storage; sync leases, Tag Loop and inventory locks are DB-based | None | Meets the audit's "document the constraint" option; run one replica. Token renewal is a JVM lock; rate limits per node; labels and workbooks on local volume (`LocalFileLabelStorage`) |
| Opus | P2-12 | The exception mapping hides real causes | P2 | web | FIXED_AND_VERIFIED | Integrity split: DUPLICATE/FK/CHECK → 409 safe messages; UNKNOWN integrity → 500; lock conflicts → 409 concurrent message; `UnexpectedRollbackException` → 500; no SQL/constraint leak | `ErrorContractFlowTest` (lock/rollback/unknown integrity); `ApiExceptionHandlerIntegrityTest`; duplicate-email integration path remains the real persistence constraint case | CHECK/FK classifications are message-heuristic on Spring/MySQL text; exotic drivers may fall through to UNKNOWN 500 (safe) |
| Opus | P3-1 | Every new entity insert runs `merge`, and some `try/catch` blocks around `save` are dead code | P3 | persistence | FIXED_AND_VERIFIED | Correctness: `createInternal` and `dispatch` use `saveAndFlush` so unique-constraint failures surface inside the existing `DataIntegrityViolationException` handlers (409). Duplicate tracking events use `saveAndFlush` similarly | `OrderFlowTest.duplicateExternalOrderIdConflictsWithoutPartialInsert`; `FulfillmentFlowTest` duplicate dispatch 409 | Performance: no `Persistable` base class; other inserts may still SELECT-before-INSERT. Not claimed eliminated globally |
| Opus | P3-2 | DRY: copy-pasted helpers and number generators | P3 | multiple | FIXED_AND_VERIFIED | Shared `PageRequests` / `TextInputs` / `ReferenceNumbers` (`SecureRandom`, `PREFIX-<time36>-<rand36>`); wired into order/fulfillment/return/batch number allocation and order/fulfillment/return helpers. Domain SHA-256 (identity/crypto/myntra) kept local | `ReferenceNumbersTest`, `TextInputsTest`; uniqueness still enforced by DB unique keys | Inventory/product/warehouse still have local `requirePage`/`blankToNull` copies (identical; deferred). PKG refs not existence-checked before insert |
| Opus | P3-3 | The tag-loop "processing lock" does not exclude concurrent requests | P3 | marketplace / tagloops | FIXED_AND_VERIFIED | `TagLoopJobRepository.findByIdAndTenantIdAndChannelConnectionIdForUpdate` (`PESSIMISTIC_WRITE`); `requireJobForUpdate` on every mutating path | `TagLoopLifecycleIntegrityFlowTest` (concurrent complete → exactly one success; concurrent value claim → one assignment) | `processingLockToken` fields are vestigial; DB row lock is the real mechanism |
| Opus | P3-4 | `picklistHtml` likely drops its activity event | P3 | orderops | FIXED_AND_VERIFIED | Assignment T: `picklistHtml` is writable `@Transactional`; both JSON and HTML paths call private `buildPicklist` + `recordPicklistGenerated` (no self-invocation / read-only join). Each genuine generation inserts one `PICKLIST_GENERATED` | `BatchPicklistCompletionFlowTest.picklistHtmlAndJsonPersistPicklistGeneratedExactlyOncePerCall` (3 generations → +3 events) | Related outstanding qty fixed under F-38 |
| Opus | P3-5 | Exceptions swallowed inside transactional methods | P3 | order / orderops | FIXED_AND_VERIFIED | List enrichment uses `WarehouseService.findName` (empty optional if missing). No `catch (RuntimeException)` around warehouse lookup. Missing names are omitted; unexpected persistence errors fail the list rather than marking rollback-only and returning success | `OrderFlowTest` (successful `warehouseName` on list). Missing-warehouse is optional omission by design | Intentionally best-effort: warehouse **name** only. `OrderActivityService.record` still ignores missing `TenantContext.userId()` for system actors. Bulk action still maps unexpected `RuntimeException` to "Unexpected error" per item (P2-10) |
| Opus | P3-6 | Schema and migration hygiene | P3 | db | DEFERRED | Redundant `idx_skus_tenant_code` (V3) and misnamed `idx_returns_warehouse_created` (V8) unchanged; V14–V20 are single-purpose | `FlywayMigrationFlowTest` (asserts version **20**) | Subjective per the audit; no cleanup migration |
| Opus | P3-7 | FKs are not tenant-composite | P3 | db | DEFERRED | No composite `(tenant_id, id)` FKs in V1–V20 | None | Defence in depth only; tenant scoping is at service level |
| Opus | P3-8 | Deactivation and archiving rules are inconsistent | P3 | inventory / warehouse | FIXED_AND_VERIFIED | Assignment V: `WarehouseService.updateStatus` rejects `INACTIVE` when open fulfillment work or on-hand/reserved balances remain (`409`); restock/write-off keep `allowArchivedSku=true` but still require an active warehouse (intentional — corrective stock ops need a live location). Documented in `ARCHITECTURE.md` | `EligibilityLifecycleFlowTest`; `ReturnIntegrityTest` (archived SKU restock/write-off); `WarehouseServiceTest` | Inactive-warehouse restock remains refused by design |
| Opus | P3-9a | Smaller items: `OrderService` (~800 lines) mixes lifecycle, bulk, preview and CSV export | P3 | order | DEFERRED | `OrderService.java` ~828 lines, bulk/preview/export still inside | None | Subjective; extraction of `OrderBulkService` not started |
| Opus | P3-9b | Smaller items: `@Lazy OrderService self` and inline fully qualified names | P3 | order | DEFERRED | `@Lazy OrderService self` and inline qualified names still present | None | Style only |
| Opus | P3-9c | Smaller items: CSV export does not escape leading `=`, `+`, `-`, `@` | P3 | order | FIXED_AND_VERIFIED | Assignment P: `CsvExport.escape` on all EXPORT cells (formula prefix + CSV quoting); used by `OrderService.bulkAction` EXPORT | `CsvExportTest`; `OrderServiceTest.exportCsvEscapesFormulaInjectionAndSpecialCharacters` | None material; same as F-53 |
| Opus | P3-9d | Smaller items: `PasswordRules` limits by characters, but bcrypt truncates at 72 bytes | P3 | identity | FIXED_AND_VERIFIED | Assignment P: `PasswordRules` enforces 8–72 **UTF-8 bytes**; register and create-member share `requireAcceptablePassword`; no silent truncation; BCrypt algorithm unchanged | `PasswordRulesTest`; `PasswordByteLimitFlowTest` | No dedicated change-password API exists; policy applies wherever passwords are set today |

---

## 5. Fable / QA audit (`docs/kainazi-one-qa-audit.md`)

Same path conventions. "Not run by reviewer" means the evidence is a committed spec/test that the reviewer read but did not execute.

### 5.1 P1 — F-01..F-10 (all REPRODUCED in the audit)

| Source | ID | Title | Severity | Module | Status | Evidence | Regression test | Remaining limitation / decision |
|---|---|---|---|---|---|---|---|---|
| Fable | F-01 | Any server error, unknown URL or wrong HTTP method is returned as `401 Authentication required` | P1 | Platform | FIXED_AND_VERIFIED | `SecurityConfig` permits `/error`; `ApiExceptionHandler` has catch-all and 404/405/409/413 handlers | `ErrorContractFlowTest`; frontend `auth.interceptor.spec.ts`, `api-error.spec.ts` | None |
| Fable | F-02 | Creating a package without typing a reference crashes (the UI default) | P1 | Packing | FIXED_AND_VERIFIED | `FulfillmentService.truncatePackageReference` (package-private, null/blank → `PKG`, longer than 40 → cut to 40) replaces the unsafe `substring(0, Math.min(40, 20))` in `createPackage`; `createPackage` also returns 400 for a blank or >40-character explicit reference. Committed in `764102a`. | `PackageReferenceTest` (short, long, blank/null inputs) | Test is unit-level on the helper (the exact expression that crashed). No HTTP test creates a package with a blank reference; the wiring is verified by reading the code only. `SellerWorkflowValidationTest` still passes an explicit reference |
| Fable | F-03 | A second fulfillment for the same order is always rejected | P1 | Fulfillment | FIXED_AND_VERIFIED | Root cause: `FulfillmentService.create` always called `orders.markProcessing`, which returns 409 unless the order is CONFIRMED, so a second fulfillment on a PROCESSING order never reached the outstanding-quantity logic. Fix: `markProcessing` is now called only when `order.status() == CONFIRMED`. Outstanding quantity comes from `FulfillmentItemRepository.sumRequestedForOrderItem` (excludes CANCELLED fulfillments). Committed in `764102a`. | `FulfillmentFlowTest.allowsSecondFulfillmentForOutstandingQuantityAfterPartialWave` (order of 4: wave of 2 → order PROCESSING → second wave of 2 returns 201 → a further default `{}` fulfillment returns 409) | Outstanding quantity excludes CANCELLED fulfillments; short-pick clamp (F-04) frees remainder for residual waves. Concurrent create covered by `FulfillmentLifecycleConcurrencyFlowTest` |
| Fable | F-04 | A short pick permanently strands the unpicked quantity; the only exit is cancelling a partly shipped order | P1 | Picking | FIXED_AND_VERIFIED | Assignment Q/Q1: on pick complete, clamp requested→picked and `releaseQuantity` shortfall from order reservation; residual waves use `ensureReservedQuantity`. Zero-pick clamp allowed by Flyway V19 (`requested_quantity >= 0`). Packed undispatched cancel releases reservation without changing on-hand | `FulfillmentFlowTest`; `FulfillmentCancelFlowTest.cancelsPackedShortPick…` / zero-pick; `SellerWorkflowValidationTest` residual wave | Release is pick-complete or cancel only; onHand unchanged on cancel |
| Fable | F-05 | "Assign warehouse" on a confirmed order leaves the reservation in the old warehouse and blocks dispatch | P1 | Bulk operations | FIXED_AND_VERIFIED | `OrderOpsHooksImpl.assertWarehouseAssignable` (NEW/ON_HOLD only; no active reservations; no open fulfillment) | `OrderLifecycleConcurrencyFlowTest` | Fixed by refusing, not by moving reservations |
| Fable | F-06 | Order total ignores line discount and line tax; the UI preview shows a different number | P1 | Orders | FIXED_AND_VERIFIED | `OrderService.createInternal` accumulates `itemsTotal` = Σ `OrderMoney.lineTotal` (gross − line discount + line tax) and passes it to `OrderMoney.orderTotal` with the order-level discount/tax/shipping; `subtotal` stays Σ gross. Committed in `764102a`. | `OrderServiceTest.orderTotalIncludesLineDiscountAndTax` (drives `createInternal`: 2×100, discount 10, tax 5, shipping 20 → subtotal 200.00, total 215.00); `OrderMoneyTest.orderTotalReflectsLineDiscountAndTax` (helper) | `OrderServiceTest` is a mocked-repository unit test, not an HTTP/DB test. `SellerWorkflowValidationTest` uses zero line discount/tax and does not assert `totalAmount`. Frontend preview parity not re-checked |
| Fable | F-07 | Concurrent return inspections restock the same units several times | P1 | Returns | FIXED_AND_VERIFIED | Return-row `FOR UPDATE` + `@Version`; restock movement idempotency key; inspect cannot change disposition after restock paths complete | `ReturnIntegrityTest.concurrentInspectionSerializesWithoutDoubleRestockPrep`; `concurrentCompletionIsSafe` (persisted on-hand/reserved + return state) | Inspect vs complete race covered by return lock; disposition change after restock remains sequential-asserted elsewhere in the same suite |
| Fable | F-08 | Confirm and cancel at the same time: cancel reports success but the order ends CONFIRMED | P1 | Orders | FIXED_AND_VERIFIED | `findByIdAndTenantIdForUpdate` in confirm/cancel/hold/release; V15 `@Version` | `OrderLifecycleConcurrencyFlowTest` | None |
| Fable | F-09 | A completed Tag Loop job can be reopened and completed again with a second set of reserved numbers | P1 | Tag Loops | FIXED_AND_VERIFIED | `validateReupload` rejects terminal jobs; `assertMutable`; COMPLETED terminal | `TagLoopLifecycleIntegrityFlowTest` (reupload, assign, complete all 409) | None |
| Fable | F-10 | Numeric Pack Log IDs are read as scientific notation, corrupting them and rejecting distinct IDs as duplicates | P1 | Tag Loops | FIXED_NOT_FULLY_VERIFIED | `TagLoopWorkbookIO.cellString` now reads NUMERIC (and cached-formula numeric) cells via `BigDecimal` plain-integer text, with a `BigDecimal.toPlainString` fallback for scientific-notation display strings; `DataFormatter` remains the path for non-numeric cells. Committed in `764102a`. | `TagLoopWorkbookIOTest.keepsLargeNumericPackLogIdsAsPlainIntegers` (numeric cell 9 007 199 254 740 991 → no `e`, digits only) | Remaining edge cases: Excel itself stores numbers with ~15 significant digits, so longer IDs are already lossy in the file and cannot be recovered; leading zeros in numeric cells are not recoverable; a *text* cell that already contains `1.23457E+14` is expanded to digits that are not the original ID; non-integer numerics lose trailing zeros (`12.50` → `12.5`). Only one test case; no formula-cell, text-cell, or duplicate-detection test. Sellers should keep Pack Log IDs formatted as Text |

### 5.2 P2 — F-11..F-40

| Source | ID | Title | Severity | Module | Status | Evidence | Regression test | Remaining limitation / decision |
|---|---|---|---|---|---|---|---|---|
| Fable | F-11 | A job can be completed after re-upload validation failed | P2 | Tag Loops | FIXED_AND_VERIFIED | `complete` rejects `reuploadMatch=false` | `TagLoopLifecycleIntegrityFlowTest`; `tag-loop-workflow.spec.ts` | None |
| Fable | F-12 | Re-importing a corrected source file into the same job fails | P2 | Tag Loops | FIXED_AND_VERIFIED | `rows.deleteAllForJob` (`@Modifying`, flush/clear) | Re-import test in Tag Loop flow tests | None |
| Fable | F-13 | After re-assigning, the old workbook is still offered for download | P2 | Tag Loops | FIXED_AND_VERIFIED | `clearGeneratedArtifacts` in `TagLoopJob` | Test expects 404 after reassign | None |
| Fable | F-14 | In the UI, changing the starting Tag Loop after the first assignment has no effect | P2 | Tag Loops | FIXED_AND_VERIFIED | `tag-loop-workflow.ts` `applyJob` keeps only `sellerEdited` rows as overrides | `tag-loop-workflow.spec.ts` "keeps seller edits sticky when changing start value" | JSDOM spec only; no browser check |
| Fable | F-15 | Row overrides are not validated | P2 | Tag Loops | FIXED_AND_VERIFIED | Assignment U: `List<@NotNull @Valid RowAssignment>` cascading bean validation (`@NotNull` rowId, `@NotBlank`/`@Size(max=120)` tagLoop); `TagLoopWorkflowService.validatedRowOverrides` rejects unknown/ineligible/duplicate/blank/oversized before any row mutation or `clearGeneratedArtifacts`; `ApiException` → 400 `BAD_REQUEST` (not 401) | `TagLoopAssignValidationFlowTest` (valid override, blank/null/malformed/unknown/ineligible/duplicate/oversized → 400, workbook intact, unauth 401, seller-edit sticky) | Frontend Tag Loop UI not changed; seller Tag Loop walkthrough still human |
| Fable | F-16 | Uploads above 1 MB are rejected although the feature allows 5 MB | P2 | Tag Loops | FIXED_NOT_FULLY_VERIFIED | `application.yml` multipart 5 MB; handler returns 413 for `MaxUploadSizeExceededException` | Frontend spec covers 413 | No backend test uploads a file between 1 MB and 5 MB |
| Fable | F-17 | The MOCK marketplace adapter shares seeded orders across tenants | P2 | Security | FIXED_AND_VERIFIED | `MockMarketplaceAdapter` keyed tenant:connection:order, bounded, disabled by default (`kainazi.marketplace.mock.enabled=false`) | `MockMarketplaceAdapterTest` | MOCK must be explicitly enabled; tests enable it |
| Fable | F-18 | Refresh-token rotation is not atomic and reuse does not revoke the session family | P2 | Security | FIXED_AND_VERIFIED | `claimActiveForRotation`; token family (V14); family revoked on reuse after grace | `RefreshTokenConcurrencyFlowTest` | Family revoke only after a configurable grace period |
| Fable | F-19 | No login throttling; refresh cookie is never marked `Secure` | P2 | Security | FIXED_NOT_FULLY_VERIFIED | `LoginAttemptGuard`; `application-prod.yml` `refresh-cookie-secure: true` | `LoginThrottleFlowTest`, `RefreshCookiesTest` | Throttle is per email hash only (no per-IP) and in-memory; non-prod default is `false` |
| Fable | F-20 | Myntra connection base URLs accept internal hosts by default | P2 | Security | FIXED_AND_VERIFIED | `MyntraUrlSafety` allowlist + private/loopback/link-local check after DNS, rechecked per request | `MyntraUrlSafetyTest` | None |
| Fable | F-21 | Myntra callbacks: open on Mockify without a key, stored twice, never processed | P2 | Marketplace | PARTIALLY_FIXED | Assignment X: `x-api-key` required in every environment; body digest dedupe (`raw:<sha256>`, unique key); oversized 413; secrets not returned; inbound row persisted then classified `IGNORED` (unsupported schema) with `replayEligible=false`; stale `PROCESSING` recoverable on explicit replay; no invented HMAC or business mapping | `MyntraCallbackAuthTest`; `MyntraCallbackInboundFlowTest`; `MyntraMarketplaceFlowTest`; `MarketplaceReliabilityTest` (ignored/succeeded replay, concurrent replay, stale PROCESSING) | No verified callback payload schema in the workbook — events stay investigation-only, not order/cancel/return actions |
| Fable | F-22 | An order on hold can be confirmed directly | P2 | Orders | PRODUCT_DECISION_REQUIRED | `OrderStatusTransitions` still allows `ON_HOLD→CONFIRMED`; `ARCHITECTURE.md` calls it an intentional product rule | `OrderStatusTransitionsTest`, `OrderFlowTest`, `OrderLifecycleConcurrencyFlowTest` reference ON_HOLD (reviewer: a hold-then-confirm test asserts it) | Owner must confirm that held orders may be confirmed without being reopened first |
| Fable | F-23 | Cancelling an order leaves its fulfillments open | P2 | Orders | FIXED_AND_VERIFIED | `OrderFulfillmentHooksImpl.cancelOpenForOrder`; `requireOpenFulfillment` | `FulfillmentLifecycleConcurrencyFlowTest` | Partially dispatched fulfillments block the cancel (409) rather than being split |
| Fable | F-24 | Releasing an order's reservation through the inventory API strands the order | P2 | Inventory | FIXED_NOT_FULLY_VERIFIED | `InventoryService.assertManualReleaseAllowed` → 409 for order-id references | `InventoryConcurrencyFlowTest` (generic release of an order reservation is 409 — see P2-2) | Guard only matches a UUID that is an existing order; `reserve` has no guard. QA reviewer found no dedicated manual-release test; engineering reviewer found one in the concurrency suite |
| Fable | F-25 | Concurrent first stock receipt for a new SKU/warehouse pair fails | P2 | Inventory | FIXED_AND_VERIFIED | `InventoryBalanceInitializer` (REQUIRES_NEW insert-if-absent then FOR UPDATE) | `InventoryConcurrencyFlowTest` ("first receipts") | None |
| Fable | F-26 | Stock of an archived SKU can neither be restocked from a return nor written off | P2 | Inventory | FIXED_AND_VERIFIED | `restock` and write-off allow archived SKUs | `ReturnIntegrityTest` (archived section), `InventoryRestockTest`, `InventoryIntegrityTest` | Archiving still has no check for stock or open orders; inactive-warehouse restock still refused (see P3-8) |
| Fable | F-27 | Re-inspection can contradict a restock that already happened | P2 | Returns | FIXED_AND_VERIFIED | `inspect` returns 409 for any change once `restockedQuantity>0`; V17 check constraint | `ReturnIntegrityTest` | None |
| Fable | F-28 | The same shipment can be RTO'd twice, blocking the RTO of another shipment | P2 | Returns | FIXED_AND_VERIFIED | `existsByTenantIdAndShipmentIdAndReturnType`; V17 unique `rto_shipment_key` | `ReturnIntegrityTest` | `assertEligible` is still per order item across shipments |
| Fable | F-29 | Shipment status moves backwards | P2 | Shipping | FIXED_AND_VERIFIED | `ShipmentStatusRank`; `Shipment` guard | `ShippingReliabilityTest` | None |
| Fable | F-30 | A cancelled booking cannot be re-booked, and the UI reports success | P2 | Shipping | FIXED_AND_VERIFIED | `requireBookable` allows NOT_BOOKED/FAILED/CANCELLED; `shipmentScopedKey` | `ShippingReliabilityTest` (book, cancel, rebook → BOOKED) | UI still sends fixed key `ui-book-<id>`; replay now shipment-scoped |
| Fable | F-31 | A failed courier booking leaves no trace | P2 | Shipping | FIXED_AND_VERIFIED | `ShippingBookingTx` commits failure state | `ShippingReliabilityTest` (502, `bookingStatus=FAILED`, `bookingError`); also `SellerWorkflowValidationTest` (booking failure → `FAILED` + `FULFILLMENT_FAILED` exception) | None |
| Fable | F-32 | Failed order imports leave no sync record, no health change and no exception | P2 | Marketplace | FIXED_NOT_FULLY_VERIFIED | `importOrder` non-transactional; `MarketplaceSyncTx` REQUIRES_NEW | `MarketplaceFlowTest` asserts a FAILED/RETRY_SCHEDULED sync row | Test does not assert connection health or the exception record for an **import** failure |
| Fable | F-33 | Failed inbound events are not stored, so replay can never be used | P2 | Marketplace | FIXED_AND_VERIFIED | `MarketplaceInboundEventTx` | `MarketplaceReliabilityTest` (inbound failure retains event and replay) | None |
| Fable | F-34 | `ORDER_UPDATED` events are marked SUCCEEDED but change nothing | P2 | Marketplace | PARTIALLY_FIXED | Now recorded as `IGNORED` ("unsupported") | `MarketplaceReliabilityTest.orderUpdatedIsIgnoredNotSucceeded` | Updates still not applied; no exception record raised |
| Fable | F-35 | The exceptions queue is never filled | P2 | Marketplace | PARTIALLY_FIXED | `exceptions.ensureOpenForSource` from sync-failure and inbound-failure paths | `MarketplaceReliabilityTest`; `SellerWorkflowValidationTest` (inventory-push failure → `MARKETPLACE_SYNC_FAILED`; booking failure → `FULFILLMENT_FAILED`) | Failed bulk confirmations and stock shortages create no exception; frontend has no create call |
| Fable | F-36 | Myntra accept/reject/cancel/ready-to-dispatch are not connected to internal orders | P2 | Marketplace | PARTIALLY_FIXED | Assignment W: accept/reject remain linked after external success; `cancelItems` and RTD/dispatch stay **intentionally unlinked** (no verified line-quantity or packet mapping; PPMP may RTD without accept). Documented in `docs/integrations/myntra-ppmp-v4.md` | `MyntraMarketplaceFlowTest` (accept idempotency; RTD/cancelItems HTTP success leaves linked order `CONFIRMED`) | Cannot fully close without production Myntra evidence for line mapping |
| Fable | F-37 | A sync operation left in PROCESSING can never be retried | P2 | Marketplace | FIXED_AND_VERIFIED | `MarketplaceSyncTx` 15-minute lease, `expireAbandonedLease` | `MarketplaceReliabilityTest.abandonedLeaseRecoveryAndExclusiveOwnership` | Reclaim needs an explicit retry; no automatic scheduler (see P1-4) |
| Fable | F-38 | Picklists include cancelled, already dispatched and unconfirmed orders | P2 | Batches | FIXED_AND_VERIFIED | Assignment T: outstanding = `max(0, ordered − Σ PickTask.picked on non-CANCELLED)` via `FulfillmentService.outstandingPickQuantityForOrderItem`; eligible orders CONFIRMED/PROCESSING/PARTIALLY_FULFILLED only; warehouse-filtered; zero lines omitted; `pickStatus` PENDING when qty>0 | `BatchPicklistCompletionFlowTest.picklistReflectsOutstandingPick…`; `OrderOpsFlowTest` (NEW excluded) | Packing-station print walkthrough still human |
| Fable | F-39 | The "Printable picklist" link returns 401 | P2 | Batches | FIXED_NOT_FULLY_VERIFIED | Assignment R: authenticated `picklistHtml()` blob/text fetch + print window (same as A-07); committed at `755b9ca` | `OrderOpsFlowTest` (authenticated `picklist.html`); no `batch-detail` spec asserts `printPicklist` | HTTP HTML verified; print-window UI path untested; packing-station walkthrough not done; picklist quantities still wrong (F-38) |
| Fable | F-40 | Parallel 401 responses each start their own token refresh | P2 | Frontend | FIXED_AND_VERIFIED | `AuthService.refresh()` shares `refreshPromise` | `auth.service.spec.ts`, `auth.interceptor.spec.ts` | JSDOM specs only |

### 5.3 P3 — F-41..F-58

| Source | ID | Title | Severity | Module | Status | Evidence | Regression test | Remaining limitation / decision |
|---|---|---|---|---|---|---|---|---|
| Fable | F-41 | Return can be completed with units not accounted for | P3 | Returns | FIXED_AND_VERIFIED | `complete` uses `ReturnQuantities.isFullyInspected` | `ReturnIntegrityTest` | None |
| Fable | F-42 | Return receipt accepts the same item twice | P3 | Returns | FIXED_NOT_FULLY_VERIFIED | `receive` rejects an already-received item (409) under a FOR UPDATE lock | None dedicated | Size-only check remains; no test for duplicate ids |
| Fable | F-43 | RTO allowed for a shipment whose tracking says `DELIVERED` | P3 | Returns | FIXED_AND_VERIFIED | `requireRtoEligibleShipment` | `ReturnIntegrityTest` ("Delivered shipment cannot RTO"); `SellerWorkflowValidationTest` (DELIVERED then `/rto` → 409) | None |
| Fable | F-44 | Booking idempotency key is not tied to the shipment | P3 | Shipping | FIXED_NOT_FULLY_VERIFIED | `shipmentScopedKey(shipmentId, key, "book")` | None for key reuse across shipments | Behaviour not asserted |
| Fable | F-45 | Booking can be cancelled after delivery; tracking sync on a cancelled booking changes its status | P3 | Shipping | FIXED_NOT_FULLY_VERIFIED | `cancelBooking` rejects DELIVERED; cancelled-booking guard in tracking sync | No dedicated assertions found | Both cases lack explicit tests |
| Fable | F-46 | Every "Generate label" click stores another label | P3 | Shipping | FIXED_AND_VERIFIED | `generateLabel` reuses label for same `bookingVersion` | `ShippingReliabilityTest` (`labelId2 == labelId1`) | None |
| Fable | F-47 | Batch lifecycle has no checks | P3 | Batches | FIXED_AND_VERIFIED | Assignment T: complete requires PROCESSING + ≥1 order + zero outstanding pick + `hasFinishedPickWorkForOrders`; pessimistic lock; 409 otherwise; OPEN/empty/outstanding/cancelled-only rejected | `BatchPicklistCompletionFlowTest.batchCompleteRejects…`; concurrent complete serializes | Frontend Complete button only on PROCESSING |
| Fable | F-48 | Order timeline: duplicate events and invalid JSON metadata | P3 | Orders | FIXED_AND_VERIFIED | Removed bulk `ORDER_ADDED_TO_BATCH` double-write; enroll is same-batch idempotent under batch row lock; V21 wipes activity rows and requires `idempotency_key`; JSON escape covers control chars; failed cancel leaves no CANCELLATION event | `OrderTimelineIntegrityFlowTest` (bulk+retry, concurrent enroll, failed cancel, parseable metadata); `OrderActivityServiceTest` | `PICKLIST_GENERATED` intentionally not deduped per generation |
| Fable | F-49 | Fulfillment list: warehouse filter applied after paging | P3 | Fulfillment | FIXED_AND_VERIFIED | Filter moved into repository query | `FulfillmentFlowTest` (filtered paging) | None |
| Fable | F-50 | SKUs of an archived product stay active and orderable | P3 | Catalog | FIXED_AND_VERIFIED | Assignment V: `archiveProduct` cascades SKU archive; `requireActiveSku` also rejects when parent product is `ARCHIVED` | `EligibilityLifecycleFlowTest`; `ProductServiceTest.archiveProductCascades…` / `requireActiveSkuRejects…` | Historical orders/balances remain readable; restock/write-off still allowed via `getSku` |
| Fable | F-51 | Manual orders accepted on inactive channel connections | P3 | Orders | FIXED_AND_VERIFIED | Assignment V: `OrderService.createInternal` requires channel `ACTIVE` → `409` with no order/items/reservations; marketplace import already gated via `requireActiveOwnedEntity` | `EligibilityLifecycleFlowTest` (inactive → 409; existing order intact) | Existing orders remain operable after later channel deactivation |
| Fable | F-52 | Stock movements: no duplicate protection and loose number handling | P3 | Inventory | PARTIALLY_FIXED | `@Max(MAX_QUANTITY)` on DTOs; idempotency key for write-off and returns (V17) | `InventoryIntegrityTest` | Manual receipts stay repeatable on purpose (decision recorded in migration comment); fractional `1.9` coercion not addressed or tested |
| Fable | F-53 | Bulk export CSV is not escaped | P3 | Orders | FIXED_AND_VERIFIED | Assignment P: `CsvExport.escape` applied to all EXPORT text fields | `CsvExportTest`; `OrderServiceTest.exportCsvEscapesFormulaInjectionAndSpecialCharacters` | Same as P3-9c |
| Fable | F-54 | Myntra bookkeeping inaccuracies | P3 | Marketplace | FIXED_AND_VERIFIED | Assignment W: packet rank monotonicity (GET cannot regress RTS); `eventTime` omitted from deterministic keys; API label `FAILED_RETRYABLE` for persisted `RETRY_SCHEDULED` (no scheduler) | `MyntraPacketRefTest`; `MyntraIdempotencyKeyTest`; `MyntraMarketplaceFlowTest` (stale GET + eventTime replay); `MarketplaceReliabilityTest` | Production Myntra still unverified; DB CHECK still stores `RETRY_SCHEDULED` |
| Fable | F-55 | Minor tenant-boundary gaps | P3 | Security | FIXED_AND_VERIFIED | **O1** `OrderExceptionService.create` / `ensureOpenForSource` call `channels.requireOwnedConnection` when `channelConnectionId` is present (null still allowed); order via `orders.get`. **O2** `FulfillmentBatchService.removeOrder` calls `orderService.get` then requires batch membership before delete/activity (404 if absent; no activity on failure). **O3** `FulfillmentService.dispatch` locks package with `findByIdAndTenantIdForUpdate` first; duplicate check is `existsByPackageIdAndTenantId` (unscoped `existsByPackageId` removed). Assignment O. | `TenantIsolationSecurityFlowTest.exceptionChannelOrderBatchRemoveAndDispatchStayTenantScoped` (Testcontainers): same-tenant channel accepted; cross-tenant/unknown channel 404; foreign order 404; null channel ok; cross-tenant/non-member remove 404 with zero activity; same-tenant remove records one `ORDER_REMOVED_FROM_BATCH`; cross-tenant/unknown/already-dispatched foreign dispatch 404 with no extra shipment | Does not invent broader MEMBER role policy (F-56). Other tenant gaps outside these three paths are out of F-55 scope |
| Fable | F-56 | MEMBER role can perform destructive operations (decision needed) | P3 | Security | FIXED_AND_VERIFIED | Same matrix as P2-6: MEMBER may run warehouse/order destructive ops (write-off, cancel order, warehouse status); OWNER-only for credentials, members, tenant. Documented + tested | `RoleAuthorizationFlowTest`; seller roles test | No separate “approver” role |
| Fable | F-57 | Tag Loop job lock has no effect; `EXCLUDED` and `FAILED` are unreachable | P3 | Tag Loops | PARTIALLY_FIXED | Job row `SELECT … FOR UPDATE` (`requireJobForUpdate`) | `TagLoopLifecycleIntegrityFlowTest` (concurrent complete) | `TagLoopRow.exclude` and `TagLoopJob.markFailed` still never called; no `@Version` on `TagLoopJob` |
| Fable | F-58 | A Tag Loop value already reserved is flagged only as a warning at assignment and fails at the last step | P3 | Tag Loops | FIXED_AND_VERIFIED | `assign` rejects reserved values with 409 | `TagLoopLifecycleIntegrityFlowTest` (concurrent assign) | None |

---

## 6. Astra / UX audit (`docs/kainazi-one-ux-audit.md`)

IDs are assigned here (see section 1). Paths are relative to `frontend/src/app/`. Evidence is code reading plus the Vitest suite (53 files / 215 tests passing at review time). **No real-browser, keyboard-only, assistive-technology, barcode-scanner, phone-width or seller walkthrough has been performed**, so no UX row is stronger than `FIXED_NOT_FULLY_VERIFIED`.

| Source | ID | Title | Severity | Module | Status | Evidence | Regression test | Remaining limitation / decision |
|---|---|---|---|---|---|---|---|---|
| Astra | A-01 | Fulfillment / Picking — "Complete" does not commit the displayed quantity | High | Fulfillment | FIXED_NOT_FULLY_VERIFIED | `features/fulfillment/fulfillment-detail.ts` `completePick()` saves entered quantity then completes; button "Complete (n)"; short-pick confirmation | `fulfillment-detail.spec.ts` "persists the edited quantity before completing a pick" | Controls not replaced by a receipt on close; rows still identified by task ID not SKU/location |
| Astra | A-02 | Fulfillment / Dispatch — tracking is shared between parcels | High | Fulfillment | FIXED_NOT_FULLY_VERIFIED | `packageDispatchDrafts` per package; inputs labelled "Tracking for {ref}" | `fulfillment-detail.spec.ts` "keeps independent tracking drafts per package" | Dispatch confirm shows package ID only; no scanner test |
| Astra | A-03 | Bulk Order Tag Loops / Assignment → Generate — a visible correction can be left out of the workbook | High | Marketplace / Tag Loops | FIXED_NOT_FULLY_VERIFIED | `tag-loop-workflow.ts` `generate()` persists unsaved edits first; "unsaved edits" status line | `tag-loop-workflow.spec.ts` "persists row edits before generate…" | No final mapping preview; no saved-revision identity on export; not checked against a physical tag roll |
| Astra | A-04 | Orders / Bulk actions — a failed eligibility preview still permits execution | High | Orders | FIXED_NOT_FULLY_VERIFIED | `order-list.ts` `previewAction()` clears preview on failure; `bulk()` aborts unless `previewValid()`; invalidated on selection change | `order-list.spec.ts` "does not execute when preview fails", "invalidates preview when selection changes" | Still a native `confirm()`; preview lists order UUIDs; "Batch id" free text |
| Astra | A-05 | Inventory / Balances and movement history — a failed filter can display old rows as the new answer | High | Inventory, Products, Warehouses | FIXED_AND_VERIFIED | Inventory already cleared on failure; Assignment AB: `product-list` / `warehouse-list` null page on failure, Retry, applied-filter labels, filtered-empty vs catalog-empty | `product-list.spec.ts` / `warehouse-list.spec.ts` initial failure, stale-after-reload, retry, empty, filter-then-fail; inventory stale-balance specs | Dependent selectors still use live option lists; no browser visual check |
| Astra | A-06 | Batches, Exceptions and Marketplace history — records after the first page are unreachable from the queue | High | Orders ops / Marketplace | FIXED_AND_VERIFIED | Backend already paged; Assignment AB: `batch-list` total/pager + clear-on-fail; `marketplace-ops` independent sync/event pagers, filter resets to page 0, clear-on-fail | `batch-list.spec.ts`; `marketplace-ops.spec.ts` page/filter/empty/stale | Exception list still lacks a dedicated pager spec; no UI search beyond backend-supported connection id filter |
| Astra | A-07 | Batches / Printable picklist; Myntra / Packet documents — output actions do not deliver what their labels promise | High | Orders ops / Marketplace | FIXED_NOT_FULLY_VERIFIED | Assignment R: authenticated picklist HTML via HttpClient + print window; picklist HTML print CSS; Myntra invoice/label fetch then authenticated blob download | `OrderOpsFlowTest` picklist.html; `MyntraMarketplaceFlowTest` document content download. No frontend spec asserts `printPicklist` or invoice/label → blob UI path | Not a moderated packing-station print run; UI paths untested in Vitest |
| Astra | A-08 | Stock, reservations, manual orders and batch assembly — users must know database IDs, yet some valid choices cannot be selected | High | Inventory, Orders, Batches | PARTIALLY_FIXED | Assignment R: inventory filters by seller SKU / warehouse code; stock forms typeahead search with totals; batch add resolves order numbers | Inventory list spec filters by UUID ids only; no spec for seller-code/warehouse-code resolve, stock typeahead, or batch order-number resolve | Reservations/order-form still need the same typeahead polish; batch number list search not added; seller-code paths implemented but untested |
| Astra | A-09 | Myntra / Inventory updates and ready-to-dispatch — partially entered lines silently disappear | High | Marketplace / Myntra | FIXED_NOT_FULLY_VERIFIED | `myntra-detail.ts` `partialIndexes` blocks submit with an "incomplete" error for RTD and inventory rows | `myntra-detail.spec.ts` RTD cases | No dedicated spec for partial inventory rows; no per-row marking or provider-outcome receipt |
| Astra | A-10 | Myntra / Environment and connection health — "not known" is interpreted as both test mode and missing credentials | High | Marketplace / Myntra | FIXED_NOT_FULLY_VERIFIED | `GET …/integration-status` (no secrets) for OWNER+MEMBER; dashboard never infers MOCKIFY from missing credentials; Mockify tab only when configured + MOCKIFY | `myntra-detail.spec.ts` covers Mockify gate for PRODUCTION only; no `/integration-status` backend test; no UNVERIFIED fixture | Credentials editor `emptyForm()` still defaults `environment: 'MOCKIFY'` for blank credential entry (dashboard health path is separate); MEMBER cannot see masked credential fields (OWNER-only) by design |
| Astra | A-11 | Orders / Filters and selection — filter chips can describe a queue that is not on screen | High | Orders | PARTIALLY_FIXED | `order-list.ts` `appliedFilters` snapshot, chips read applied values, "drafts not applied" note | `order-list.spec.ts` "distinguishes applied filters from drafts" | Applied query/page not in URL (only `?status=`); selection cleared per load; pager re-reads draft fields |
| Astra | A-12 | Shared buttons / Orders bulk bar and Myntra section switching — primary, secondary and destructive buttons look identical | High | Shared styles / Orders / Myntra | FIXED_NOT_FULLY_VERIFIED | Primary catch-all excludes `.secondary`/`.danger`; Myntra tabs set `aria-current` | Code/CSS review only; no `aria-current` or specificity assertion in `myntra-detail.spec.ts` | No automated CSS specificity assertion in CI |
| Astra | A-13 | Orders / SLA and exception triage — the most urgent rows don't stand out | High | Orders / Shared badges | FIXED_NOT_FULLY_VERIFIED | Badge tones for OVERDUE/DUE_SOON/OK/NONE; relative overdue/due-in labels on order list | `status-badge` spec maps generic statuses only (not OVERDUE/DUE_SOON); order-list fixtures use `slaState: 'NONE'` — no `slaLabel` assertion | Exception queue urgency styling still informational |
| Astra | A-14 | Home and navigation / Starting a shift — the landing page is account administration | Medium | Home / Shell | PARTIALLY_FIXED | `features/home` "Work queues" card with counts and links (`workQueues()`) | `home.spec.ts` "renders work queues…", "does not keep queues after a failed reload" | Still identity-first; queues are tenant-wide not warehouse-scoped; no resumable tag jobs. Landing-page scope is partly a product decision |
| Astra | A-15 | Order details / Daily decisions are below the evidence trail | Medium | Orders | FIXED_AND_VERIFIED | Assignment AB: order number/channel in header; summary, exceptions, actions above timeline; single "Open fulfillment"; Cancel as danger; responsive summary grid | `order-detail.spec.ts` hierarchy + action visibility + refresh-after-mutation | Returns not embedded on this screen (separate module); no browser layout check |
| Astra | A-16 | Exceptions and batches / Creation, filtering and resolution lack context | Medium | Orders ops | FIXED_AND_VERIFIED | Assignment AB: resolve requires an operator note (no hardcoded "Resolved from queue"); batch create warehouse separated from status filter panel | `batch-list.spec.ts` create/filter separation; resolve note enforced in `exception-list.ts` | No dedicated exception-list component spec yet |
| Astra | A-17 | Tag Loops / Resume, review and manual portal handoff — the "stepper" does not guide the work | Medium | Marketplace / Tag Loops | PARTIALLY_FIXED | `canGenerateNow`, `canAssignNow`, `canDownloadNow` gating | `tag-loop-workflow.spec.ts` | Stepper still non-interactive; all sections render; no resume-to-step; portal-upload semantics are partly a product decision |
| Astra | A-18 | Shipping, Channels and courier setup / Recognition gives way to technical recall | Medium | Shipping / Channels | PARTIALLY_FIXED | `shipment-list.html` "Shipment ref or AWB" search and booking-status filter | `shipment-list.spec.ts` "searches by AWB and booking status via backend filters" | `channel-detail.html` still "Credentials JSON" and names `KAINAZI_SECRETS_KEY`; courier form JSON textarea; no safe connection test |
| Astra | A-19 | Shared AppShell / Mobile and tablet keyboard navigation — focus enters invisible or covered UI | High | Shell | FIXED_NOT_FULLY_VERIFIED | `shared/app-shell.*` skip link, drawer `inert`/`aria-hidden`, focus to Close, Tab trap, Escape/backdrop restore, `#main-content` focus on route change; `docs/accessibility.md` | App-shell specs (drawer focus, Escape, Tab) | No browser or screen-reader run at 390 px; focus lands on `main` not the heading; specs do not exercise CSS |
| Astra | A-20 | Orders and Inventory / Narrow-screen tables hide the information needed for the decision | High | Orders, Inventory, Shipping, Returns, Exceptions | FIXED_NOT_FULLY_VERIFIED | Assignment AB: priority columns + inline secondary identity on products, warehouses, batches, marketplace ops, order detail; existing order/inventory/exception utilities retained | CSS/markup review + component renders; **no browser viewport verification** | Unverified at 1440/768/390 px; shipping booking column still primary by design |
| Astra | A-21 | Repeated entry fields / Picking, returns receiving and tag assignments — controls lack row-specific accessible names | High | Fulfillment, Returns, Tag Loops | PARTIALLY_FIXED | Assignment AB: pick/return labels include SKU id + qty context; resolve-note and replay labelled; tag-loop already uses pack-log/SKU | Component templates / accessible queries in related specs | PickTask/ReturnItem APIs still lack seller SKU codes (UUID skuId in labels); no screen-reader pass; Myntra partial rows still generic |
| Astra | A-22 | Shared controls and status text / Contrast drops in interactive and warning states | Medium | Shared styles | FIXED_NOT_FULLY_VERIFIED | `_tokens.scss` `--accent-hover` #0b5f59, `--warning` #92400e, `--border-strong` #8b96a5; `_base.scss` `:focus-visible` outline. Reviewer's calculation: 7.51:1, 6.19:1, 3.00:1, 5.47:1 | None (calculation only; no contrast test in CI) | Downgraded from the reviewer's "verified" because evidence is a manual calculation; disabled buttons (opacity 0.55) and other states not audited |
| Astra | A-23 | Manual order and stock entry / Validation identifies a form, not the correction | Medium | Orders / Inventory | FIXED_AND_VERIFIED | Assignment AB: `createOrderFormErrors` / stock field errors with `aria-invalid` + describedby; focus first invalid; stock confirm names SKU + warehouse; `parseApiError` fieldErrors mapped | `order-validation.spec.ts`; `inventory-validation.spec.ts`; `inventory-stock-form.spec.ts` | Warehouse/product create forms not rewritten; no movement receipt UI |
| Astra | A-24 | Empty, loading and failure messages — "No work" is confused with "not loaded" or "no match" | Medium | Tag Loops, Products, Inventory, Login | FIXED_AND_VERIFIED | Assignment AB: product/warehouse filtered-empty vs catalog-empty; tag-loop empty gated on `!loading()`; error+Retry on product/warehouse/batch/marketplace | product/warehouse/batch/marketplace specs | Login still uses a generic error message (out of AB queue screens) |
| Astra | A-25 | Success and failure after actions / Recovery can encourage a duplicate attempt | Medium | Orders, Tag Loops, Fulfillment | FIXED_AND_VERIFIED | Assignment AB: `order-detail` mutation success kept when history/ops refresh fails (`refreshWarning`); exception resolve same pattern | `order-detail.spec.ts` "reports refresh failure after successful mutation…" | Native `confirm()` still used for lifecycle actions |
| Astra | A-26 | Top-10 #1: Make pick and dispatch commit exactly what the worker sees | High (rank 1) | Fulfillment | FIXED_NOT_FULLY_VERIFIED | See A-01, A-02 | See A-01, A-02 | SKU/location-first pick tasks not done |
| Astra | A-27 | Top-10 #2: Make the physical tag roll, saved assignments and Excel file agree | High (rank 2) | Tag Loops | PARTIALLY_FIXED | See A-03 | See A-03 | No mapping preview or revision identity; portal handoff vs local completion not separated |
| Astra | A-28 | Top-10 #3: Make bulk work safe to review and easy to recover | High (rank 3) | Orders | PARTIALLY_FIXED | See A-04, A-11 | See A-04, A-11 | Order numbers not shown in review; partial-success handling not verified |
| Astra | A-29 | Top-10 #4: Search or scan the identifiers a seller actually has | High (rank 4) | Cross-module | PARTIALLY_FIXED | AWB/reference search for shipments; order list `q` search; Assignment R: inventory SKU/warehouse code resolve + stock typeahead + batch order-number resolve | `shipment-list.spec.ts`; inventory-list / stock-form / batch-detail specs | Reservations/order-form typeahead and batch-number list search still incomplete (A-08) |
| Astra | A-30 | Top-10 #5: Make stock trustworthy under failure | High (rank 5) | Inventory | PARTIALLY_FIXED | See A-05 (now FIXED_AND_VERIFIED for stale lists) | See A-05 | No before/after stock receipt UI |
| Astra | A-31 | Top-10 #6: Let staff finish and hand over the entire queue | High (rank 6) | Orders ops / Marketplace | PARTIALLY_FIXED | See A-06, A-16 (paged queues + resolve notes) | See A-06, A-16 | Exception-list pager still lacks a dedicated Vitest; handover notes are free text only |
| Astra | A-32 | Top-10 #7: Deliver printable documents at the packing station | High (rank 7) | Batches / Myntra / Shipping | FIXED_NOT_FULLY_VERIFIED | See A-07 | See A-07 | No live packing-station print walkthrough |
| Astra | A-33 | Top-10 #8: Start the shift with an actionable work queue | High (rank 8) | Home | PARTIALLY_FIXED | See A-14 | See A-14 | Not warehouse-scoped; no local-time deadline; no resumable tag jobs |
| Astra | A-34 | Top-10 #9: Make the Myntra console distinguish ready, incomplete and unknown | High (rank 9) | Marketplace / Myntra | PARTIALLY_FIXED | A-09 done; A-10 FIXED_NOT_FULLY_VERIFIED via `integration-status` | See A-09, A-10 | No seller-language outcome summary; production Myntra not validated |
| Astra | A-35 | Top-10 #10: Design the narrow-screen and keyboard workflow around the decision, not the desktop table | High (rank 10) | Shell / Tables / Styles | PARTIALLY_FIXED | A-19, A-20, A-21, A-22 addressed in part; A-12 FIXED_NOT_FULLY_VERIFIED (button CSS specificity) | See A-19..A-22, A-12 | Phone and keyboard/SR checks not run |

---

## 7. Unresolved P0 / P1 and remaining severity bands

### 7.1 P0

**None unresolved.** Both Opus P0 findings (P0-1 secrets fail-open, P0-2 reservation double-decrement) are `FIXED_AND_VERIFIED`. Fable and Astra raised no P0. Re-confirmed at HEAD `755b9ca` (Assignment S suite).

### 7.2 P1-band

**No Opus or Fable P1 is OPEN.** F-04 and P1-3 are `FIXED_AND_VERIFIED` (Assignment Q). Remaining P1 thin-verification:

| Source | ID | Status | Gap |
|---|---|---|---|
| Opus | P1-1 | FIXED_AND_VERIFIED | Assignment Z concurrency suite (confirm/cancel/multi-SKU/pick-complete/return inspect+complete) |
| Fable | F-07 | FIXED_AND_VERIFIED | Parallel inspection + completion verified against DB state |
| Fable | F-10 | FIXED_NOT_FULLY_VERIFIED | Excel precision / text-cell / leading-zero edge cases |
| Fable | F-02 | FIXED_AND_VERIFIED | Helper unit test only; no HTTP blank-reference case |
| Fable | F-06 | FIXED_AND_VERIFIED | Mocked-repository unit test; no end-to-end total assertion |

### 7.3 Remaining OPEN by severity (not P0/P1)

| Band | IDs | Blocking character |
|---|---|---|
| Opus P3 OPEN | (none from AA — P3-2 closed) | |
| Fable P3 OPEN | (none from AA — F-48 closed) | |
| Astra OPEN | (none from AB — A-15/A-23 closed) | **no Astra finding remains OPEN** |

### 7.4 Astra High still incomplete (none OPEN; PARTIAL or thin verification)

- **FIXED_NOT_FULLY_VERIFIED High:** A-01, A-02, A-03, A-04, A-07, A-09, A-10, A-12, A-13, A-19, A-20, A-22, A-26, A-32 (and related).
- **PARTIALLY_FIXED High:** A-08, A-11, A-21, A-27..A-31, A-33..A-35.

### 7.5 Narrative reconciliation (A–R)

At `b3d15d7` F-02/F-03/F-04/F-06/F-10 were still open vs Assignment A–M claims. N fixed F-02/F-03/F-06/F-10. Q fixed F-04/P1-3/F-56/P2-6. R moved A-07/A-10/A-12/A-13/A-32/F-39 to `FIXED_NOT_FULLY_VERIFIED` and A-08/A-29 forward as `PARTIALLY_FIXED`. S did not change statuses based on narratives alone.

---

## 8. Product decisions still required

| ID(s) | Decision needed | Current behaviour | Options |
|---|---|---|---|
| F-22 | May an `ON_HOLD` order be confirmed directly, or must it be reopened to NEW first? | `ON_HOLD→CONFIRMED` is allowed and documented as intentional in `ARCHITECTURE.md`; tests assert it. `SellerWorkflowValidationTest` itself uses hold → reopen → confirm | Keep (record the owner's sign-off) or remove the transition and add a regression test |
| F-56 / P2-6 | What may a MEMBER do? | **Decided (Q):** MEMBER daily ops including write-off / order cancel; OWNER-only credentials, members, tenant. Matrix: `docs/authorization-matrix.md` | — |
| P2-6 (related) | Should destructive/financial operations get a separate role or approval step? | Not designed — no third role in Q | Future product decision if needed |
| F-04 / P1-3 | Short-pick remainder + single-fulfillment cancel | **Decided (Q):** auto-release shortfall + residual waves; individual fulfillment cancel without cancelling the order | Implemented |
| F-03 (resolved) | Split shipments as separate fulfillment waves | Confirmed with F-04 residual-wave behaviour | — |
| F-52 | Should manual stock receipts be idempotent? | Intentionally repeatable (migration comment) | Keep, or require idempotency keys for manual receipts |
| F-36 | Should RTD and `cancelItems` be linked to internal orders? | Accept/reject are linked; RTD intentionally not; dispatch never calls Myntra | Owner/integration decision; cannot be validated without real Myntra |
| P2-11 | Single replica acceptable for launch? | Documented single-instance constraints | Accept for pilot, or invest in shared throttle/token state |
| A-14 / A-17 | Landing-page scope and meaning of "complete" for portal-uploaded Tag Loops | Work-queue card added; stepper not interactive | Product call, then UX work |
| P3-8 | Should warehouses with stock be deactivatable, and should returns restock into inactive warehouses? | Decided in Assignment V: refuse deactivate while stock/reservations/open fulfillment remain; restock/inspect still require an active warehouse | Closed as FIXED_AND_VERIFIED |

---

## 9. Pilot blockers vs production-launch blockers

### 9.1 Pilot blockers (process / operational; not unresolved P0)

| ID / theme | Why it blocks a responsible pilot |
|---|---|
| Seller acceptance absent | No moderated walkthrough sign-off |
| P2-11 | Pilot must run single-replica + local files, or redesign |
| Seller packing-station / Tag Loop acceptance | F-38/F-47/P3-4/F-15 fixed in code; still need moderated print/complete and Tag Loop walkthrough |

### 9.2 Production-launch blockers

| ID / theme | Why it blocks production launch |
|---|---|
| F-21 | Callbacks never become domain actions |
| F-36 + real Myntra | Incomplete order linking; no production/sandbox partner proof |
| Real courier | MANUAL/MOCK only; TX split is coded but not live-courier proven |
| P2-11 (HA) | Multi-replica unsafe for throttle/token/local storage |
### 9.3 Deferred technical debt (not launch-critical by themselves)

P3-6, P3-7, P3-9a, P3-9b.

---

## 10. Real-world validation and suite results

### 10.1 Non-test evidence still required

- **Seller acceptance:** none exists for any row. None is claimed here.
- **Production Myntra:** MOCK adapters, `MyntraTestServer`, and contract/unit tests only. F-21, F-34, F-36, F-54 unproven against the real service.
- **Real courier / printers / packing station:** not done (A-07 / A-32 / F-39).
- **Physical tag roll vs workbook:** not done (A-03 / A-27).
- **Real-device UX:** A-19..A-21 and A-35 need browser, keyboard-only and screen-reader passes at 1440 / 768 / 390 px.

See `docs/seller-workflow-validation.md` for the automated seller-day scenario and its limits.

### 10.2 Assignment S automated suite results

| Command | Result |
|---|---|
| `cd frontend && npx ng test --watch=false` | **53** test files, **215** tests passed (Vitest / JSDOM) |
| `cd frontend && npx ng build --configuration=production` | **SUCCESS** → `frontend/dist/kainazi-one` |
| `cd backend && ./mvnw test package` (Assignment S) | **268** tests, 0 failures; BUILD SUCCESS (Flyway V19). |
| `cd backend && ./mvnw test package` (Assignment T) | **Tests run: 272, Failures: 0, Errors: 0, Skipped: 0**; **BUILD SUCCESS**; jar rebuilt. Includes new `BatchPicklistCompletionFlowTest` (4 methods). |
| `cd backend && ./mvnw test package` (Assignment U) | **Tests run: 273, Failures: 0, Errors: 0, Skipped: 0**; **BUILD SUCCESS**; jar rebuilt. Includes new `TagLoopAssignValidationFlowTest`. |
| `cd frontend && npx ng test --watch=false` (Assignment U) | **53** test files, **215** tests passed |
| `cd frontend && npx ng build --configuration=production` (Assignment U) | **SUCCESS** → `frontend/dist/kainazi-one` |
| `cd backend && ./mvnw test package` (Assignment V) | **Tests run: 277, Failures: 0, Errors: 0, Skipped: 0**; **BUILD SUCCESS**; includes `EligibilityLifecycleFlowTest`. |
| `cd frontend && npx ng test --watch=false` (Assignment V) | **53** test files, **215** tests passed |
| `cd frontend && npx ng build --configuration=production` (Assignment V) | **SUCCESS** → `frontend/dist/kainazi-one` |
| `cd backend && ./mvnw test package` (Assignment W) | **Tests run: 284, Failures: 0, Errors: 0, Skipped: 0**; **BUILD SUCCESS**; jar rebuilt. Includes `MyntraPacketRefTest` (6), `MyntraIdempotencyKeyTest` (1), `MyntraMarketplaceFlowTest` (stale GET, eventTime replay, unlinked RTD/cancelItems). |
| `cd frontend && npx ng test --watch=false` (Assignment W) | **53** test files, **215** tests passed |
| `cd frontend && npx ng build --configuration=production` (Assignment W) | **SUCCESS** → `frontend/dist/kainazi-one` |
| `cd backend && ./mvnw test package` (Assignment X) | **Tests run: 288, Failures: 0, Errors: 0, Skipped: 0**; **BUILD SUCCESS**. Includes `MyntraCallbackInboundFlowTest` (2) and extra `MarketplaceReliabilityTest` inbound replay cases. |
| `cd frontend && npx ng test --watch=false` (Assignment X) | **53** test files, **215** tests passed |
| `cd frontend && npx ng build --configuration=production` (Assignment X) | **SUCCESS** → `frontend/dist/kainazi-one` |

Environment: JDK 21, Docker/Testcontainers MySQL 8.4 required for backend integration tests. No production DB operations were run.
