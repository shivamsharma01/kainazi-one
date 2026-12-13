# Kainazi One — Audit Closure Register

## Executive summary

| Area | Status at HEAD `764102a` |
|---|---|
| **Unresolved security / correctness blockers (P0)** | **None.** P0-1 (secrets fail-open) and P0-2 (reservation double-decrement) are `FIXED_AND_VERIFIED`. |
| **Unresolved P1-band** | **F-04** short-pick remainder stranded (`PRODUCT_DECISION_REQUIRED`); **P1-3** no single-fulfillment cancel (`PARTIALLY_FIXED`; order-cancel cascade is done). |
| **Pilot blockers (product / ops, not P0)** | Short-pick policy (F-04); MEMBER destructive scope undecided (F-56 / P2-6); single-instance deploy + local file storage (P2-11); packing-station document download gaps (A-07 / F-39); no seller walkthrough sign-off. |
| **Product decisions required** | F-04 / P1-3, F-22, F-56 / P2-6, F-52, F-36, P2-11, A-14 / A-17, P3-8 (see §8). |
| **Deferred technical debt** | Opus P2-11, P3-6, P3-7, P3-9a, P3-9b; module-boundary bypasses (P2-5) remain OPEN. |
| **External / real-world verification still required** | Production or approved-sandbox Myntra; real courier + labels/printers; physical tag-roll vs workbook; browser/keyboard/SR UX; moderated seller acceptance (see `docs/seller-workflow-validation.md`). |

Automated suites green ≠ seller acceptance. MOCK / Mockify ≠ production Myntra approval. Not every finding is fixed.

---

## 1. Scope, baseline and method

| Item | Value |
|---|---|
| Audited baseline commit | `a6d3fcb` ("Allow tracking a local videos directory") — the commit all three audits were written against |
| Verification target | **HEAD `764102a`** (Assignment N committed on top of Assignment M `b3d15d7`). Clean working tree at register reconciliation. Statuses for F-02, F-03, F-06, F-10 and Tag Loop sync/idempotency fixes reflect **committed** code and tests. |
| Source audits (unchanged) | `docs/kainazi-one-engineering-audit.md` (Opus), `docs/kainazi-one-qa-audit.md` (Fable), `docs/kainazi-one-ux-audit.md` (Astra) |
| Method | Read-only reviews of code and tests after Assignments A–N; F-02, F-03, F-04, F-06 and F-10 re-checked against HEAD source. Full suites re-run on 2026-12-13 after the Tag Loop sync/idempotency fixes. |
| What "verified" means | An automated test at HEAD asserts the behaviour (see suite results below). It does **not** mean a seller accepted it. |

### Caveats about evidence

- Backend full suite on 2026-12-13 at Assignment N: `./mvnw -B test` → **232 tests, 0 failures, 0 errors, BUILD SUCCESS** (Testcontainers MySQL 8.4, Flyway through **V18**). Includes `SellerWorkflowValidationTest` (2), `TagLoopFlowTest`, `TagLoopLifecycleIntegrityFlowTest`, `PackageReferenceTest`, `FulfillmentFlowTest`, and marketplace reliability tests. Reconfirmed after commit `764102a`.
- Backend package: `./mvnw -B -DskipTests package` → BUILD SUCCESS.
- Frontend suite: `npm test` → **53 files / 215 tests passed** (Vitest/JSDOM). Frontend production build: `npm run build` → SUCCESS. No real-browser, keyboard, screen-reader, scanner, phone-width or seller walkthrough was done. Layout, focus and responsive claims remain at best `FIXED_NOT_FULLY_VERIFIED`.
- `SellerWorkflowValidationTest` is committed at HEAD and runs on the MOCK channel only. It is not evidence about production Myntra.
- The three original audit files are committed under `docs/` for reference and were not modified by Assignments N/N2.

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

### 2.1 By audit source and status

Rows counted: **123** (Opus 30, Fable 58, Astra 35). Astra's 10 top-ten rows are mapping rows onto A-01..A-25, so the number of *distinct* findings is **113**.

| Source | Rows | FIXED_AND_VERIFIED | FIXED_NOT_FULLY_VERIFIED | PARTIALLY_FIXED | OPEN | PRODUCT_DECISION_REQUIRED | DEFERRED | NOT_APPLICABLE |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Opus / engineering (P0-1..P3-9d) | 30 | 6 | 2 | 8 | 8 | 1 | 5 | 0 |
| Fable / QA (F-01..F-58) | 58 | 30 | 9 | 6 | 10 | 3 | 0 | 0 |
| Astra / UX A-01..A-25 | 25 | 0 | 7 | 11 | 7 | 0 | 0 | 0 |
| Astra / UX top-10 mapping A-26..A-35 | 10 | 0 | 1 | 8 | 1 | 0 | 0 | 0 |
| **Total rows** | **123** | **36** | **19** | **33** | **26** | **4** | **5** | **0** |
| **Total distinct (excl. A-26..A-35)** | **113** | **36** | **18** | **25** | **25** | **4** | **5** | **0** |

### 2.2 Opus by severity

| Severity | Rows | FIXED_AND_VERIFIED | FIXED_NOT_FULLY_VERIFIED | PARTIALLY_FIXED | OPEN | PRODUCT_DECISION_REQUIRED | DEFERRED |
|---|---:|---:|---:|---:|---:|---:|---:|
| P0 | 2 | 2 | 0 | 0 | 0 | 0 | 0 |
| P1 | 4 | 2 | 1 | 1 | 0 | 0 | 0 |
| P2 | 12 | 1 | 1 | 6 | 2 | 1 | 1 |
| P3 (incl. P3-9a..d) | 12 | 1 | 0 | 1 | 6 | 0 | 4 |
| **Total** | **30** | **6** | **2** | **8** | **8** | **1** | **5** |

### 2.3 Fable by severity band

| Band | Rows | FIXED_AND_VERIFIED | FIXED_NOT_FULLY_VERIFIED | PARTIALLY_FIXED | OPEN | PRODUCT_DECISION_REQUIRED |
|---|---:|---:|---:|---:|---:|---:|
| P1 (F-01..F-10) | 10 | 7 | 2 | 0 | 0 | 1 |
| P2 (F-11..F-40) | 30 | 18 | 4 | 4 | 3 | 1 |
| P3 (F-41..F-58) | 18 | 5 | 3 | 2 | 7 | 1 |
| **Total** | **58** | **30** | **9** | **6** | **10** | **3** |

### 2.4 Astra by priority

| Priority | Rows | FIXED_AND_VERIFIED | FIXED_NOT_FULLY_VERIFIED | PARTIALLY_FIXED | OPEN |
|---|---:|---:|---:|---:|---:|
| High (A-01..A-13, A-19..A-21, A-26..A-35) | 26 | 0 | 7 | 13 | 6 |
| Medium (A-14..A-18, A-22..A-25) | 9 | 0 | 1 | 6 | 2 |
| **Total** | **35** | **0** | **8** | **19** | **8** |

---

## 3. Cross-audit reading notes

- **The three audits overlap.** Same defect, different IDs: P1-2 ≈ F-05; P1-1 ≈ F-07 / F-08; P1-3 ≈ F-23 (and F-04 for the "no standalone fulfillment cancel" half); P1-4 ≈ F-37; P2-2 ≈ F-24; P2-3 ≈ F-25; P2-6 ≈ F-56; P3-3 ≈ F-57; P3-8 ≈ F-26; P3-9c ≈ F-53; P2-1 ≈ F-31 / F-32 / F-33. Statuses were assessed per audit; a few differ by scope (for example P1-3 is `PARTIALLY_FIXED` because there is still no single-fulfillment cancel, while F-23 — "cancelling an order leaves fulfillments open" — is `FIXED_AND_VERIFIED`).
- **Fix strategy differs from audit proposals.** Opus proposed `@Version` on many aggregates; the repo instead uses `PESSIMISTIC_WRITE` on the order row and the return row. Only `SalesOrder` (V15) and `SalesReturn` (V17) gained `@Version`. `Fulfillment`, `FulfillmentItem`, `FulfillmentPackage`, `Shipment` have no `@Version`.
- **Assignment claims vs. HEAD, and the Assignment N fixes.** At `b3d15d7` the first-pass review found F-02, F-03, F-04, F-06 and F-10 unfixed, contrary to the Assignment A–M narrative. Assignment N (`764102a`) committed: **F-02** (`truncatePackageReference`), **F-03** (`markProcessing` only when the order is CONFIRMED), **F-06** (order total from Σ line totals), **F-10** (numeric-cell reading in `TagLoopWorkbookIO`), plus Tag Loop sync visibility / regenerate idempotency. **F-04 is not fixed**: it is a documented limitation awaiting a product decision. `SellerWorkflowValidationTest` short-picks, asserts a second fulfillment is 409, then cancels to release remaining reservations; quantity-limited second waves (F-03) are covered by `FulfillmentFlowTest`.
---

## 4. Opus / engineering audit (`docs/kainazi-one-engineering-audit.md`)

Paths below are under `backend/src/main/java/com/kainazi/one/` and tests under `backend/src/test/java/com/kainazi/one/` unless stated.

| Source | ID | Title | Severity | Module | Status | Evidence | Regression test | Remaining limitation / decision |
|---|---|---|---|---|---|---|---|---|
| Opus | P0-1 | Secret configuration fails open: known JWT and encryption keys are shipped as defaults | P0 | security / config | FIXED_AND_VERIFIED | `application.yml` now `${KAINAZI_JWT_SECRET:}` / `${KAINAZI_SECRETS_KEY:}` (blank → startup failure); dev values moved to `application-local.yml`; `SecuritySecretsValidator` (`@PostConstruct`) rejects blank, under 32 bytes, known dev defaults, control characters; `ProductionSafetyValidator` (`@Profile("prod")`); `JwtService` and `CredentialCipher` keep length guards | `SecuritySecretsValidatorTest`, `ProductionSafetyValidatorTest`, `JwtServiceTest`, `CredentialCipherTest` | `application.yml` still defaults DB user/password to `kainazi` and `useSSL=false`; `prod` profile overrides and validates these |
| Opus | P0-2 | Concurrent release or consume of the same reservation double-decrements `reserved_quantity` | P0 | inventory | FIXED_AND_VERIFIED | `InventoryService.releaseLocked` / `consumeReservation` lock balance then re-read reservation via `findActiveForUpdate` (`PESSIMISTIC_WRITE`), 409 if no longer ACTIVE; `releaseAllForReference` sorts by (sku, warehouse) | `InventoryConcurrencyFlowTest` (double release, double consume, release vs consume, crossed order; Testcontainers) | No reconciliation tool for already-corrupt production data (audit noted this) |
| Opus | P1-1 | Aggregates are not versioned or locked, so state-machine checks race (orders, fulfillments, returns) | P1 | order / fulfillment / returns | FIXED_NOT_FULLY_VERIFIED | `SalesOrder` `@Version` (V15) + `requireOrderForUpdate` in confirm/cancel/hold/`requireFulfillableOrder`/`requireActiveForFulfillmentWork`/`markProcessing`/`syncFulfillmentProgress`; `SalesReturn` `@Version` (V17) + `findForUpdate`; `FulfillmentPackageRepository.findByIdAndTenantIdForUpdate`; V17 idempotency key on `inventory_movements`; `ApiExceptionHandler.handleLockConflict` → 409 | `OrderLifecycleConcurrencyFlowTest`, `FulfillmentLifecycleConcurrencyFlowTest`, `ReturnIntegrityTest.concurrentCompletionIsSafe` | No `@Version` on fulfillments/items/packages/shipments/return items. No concurrent test for two inspections of one return (protected by return row lock + DB idempotency key only) and none for concurrent pick/pack on a shared item (serialised only via the order-row lock in `requireOpenFulfillment`) |
| Opus | P1-2 | `assignWarehouse` re-points lines of already-reserved orders, stranding stock and blocking dispatch | P1 | orderops / order | FIXED_AND_VERIFIED | `OrderOpsHooksImpl.assertWarehouseAssignable` allows only NEW/ON_HOLD, rejects if active reservations or non-cancelled fulfillment exist; `preview` uses same rule; order row locked | `OrderLifecycleConcurrencyFlowTest` (NEW reassign OK; CONFIRMED reassign rejected) | `orderops` still writes `OrderItem` via repositories (see P2-5). Audit's optional "release-then-reserve" path for confirmed orders not implemented (refused instead) |
| Opus | P1-3 | Fulfillments can never be cancelled, and order cancellation does not cascade | P1 | fulfillment / order | PARTIALLY_FIXED | `OrderFulfillmentHooksImpl.cancelOpenForOrder` cancels open fulfillments with history, 409 if quantity already dispatched; `OrderService.cancel` calls it before releasing reservations; `requireOpenFulfillment` blocks pick/pack/dispatch on CANCELLED/cancelled-order work | `FulfillmentLifecycleConcurrencyFlowTest` | **No `FulfillmentService.cancel` / single-fulfillment cancel API.** A fulfillment created by mistake still consumes the line's outstanding quantity until the whole order is cancelled; cancelling a partially dispatched fulfillment is refused (409) |
| Opus | P1-4 | Sync operations stuck in `PROCESSING` block their idempotency key permanently | P1 | marketplace | FIXED_AND_VERIFIED | V16 `processing_lease_expires_at` / `processing_owner`; `MarketplaceSyncTx.beginCommitted` (REQUIRES_NEW) fails an expired lease with `LEASE_EXPIRED` and lets the key claim a new attempt; live lease → 409; `expireAbandonedLease` | `MarketplaceReliabilityTest.abandonedLeaseRecoveryAndExclusiveOwnership` | `RETRY_SCHEDULED` status name still exists with no scheduler / `next_retry_at`; retry is explicit and an expired lease never auto-replays the external call (by design) |
| Opus | P2-1 | External I/O inside DB transactions, with failure bookkeeping rolled back | P2 | shipping / marketplace | PARTIALLY_FIXED | `ShippingService.book` no longer `@Transactional`; `ShippingBookingTx` (REQUIRES_NEW) commits pending/failure/success; `MarketplaceSyncTx` and `MarketplaceInboundEventTx` REQUIRES_NEW; `pushInventory` and `importOrder` non-transactional | `ShippingReliabilityTest`, `MarketplaceReliabilityTest` | `ShippingService.cancelBooking`, `generateLabel`, `syncTracking` are still `@Transactional` and call the provider inside the transaction; cancel has no failure audit. Latent today because providers are MANUAL and MOCK only |
| Opus | P2-2 | Order reservations can be released or created through the generic inventory endpoints | P2 | inventory | PARTIALLY_FIXED | `InventoryService.release` → `assertManualReleaseAllowed` returns 409 when the reference UUID is an existing order in the tenant | `InventoryConcurrencyFlowTest` (generic release of an order reservation is 409, stock stays reserved) | `reserve()` has **no** equivalent guard (a member can pre-reserve under an order id so confirm fails "already reserved"); no `MANUAL:` prefix; endpoints have no role check |
| Opus | P2-3 | First-receipt race in `lockOrCreateBalance` cannot recover | P2 | inventory | FIXED_AND_VERIFIED | `InventoryBalanceInitializer.ensureExists` (REQUIRES_NEW, `insertIgnoreBalance`), then `findForUpdate` | `InventoryConcurrencyFlowTest` (4 concurrent first receipts; on-hand 12) | None |
| Opus | P2-4 | Lock ordering can deadlock multi-line operations | P2 | order / inventory | FIXED_NOT_FULLY_VERIFIED | `OrderService.aggregateItemsSorted` (sku, warehouse); `confirm` takes order lock first; `FulfillmentService.dispatch` sorts before consuming; `InventoryLockKeys`; `handleLockConflict` → 409 | `InventoryConcurrencyFlowTest` crossed `reserve` (accepts 200 or 409 only) | No test runs two orders with opposite line order through `confirm`; crossed test calls `reserve` directly and does not prove deadlock-freedom; 409 text says "inventory record" for every lock conflict |
| Opus | P2-5 | Module boundaries are documented but bypassed | P2 | architecture | OPEN | `orderops` imports order/fulfillment repositories (`OrderOpsHooksImpl`, `FulfillmentBatchService`, `OperationalQueueService`); `shipping` uses `fulfillment.ShipmentRepository`; `marketplace` uses `InventoryBalanceRepository`, `ChannelConnectionRepository`, `shipping.CredentialCipher`, `shipping.storage.LabelStorage`; no ArchUnit in `pom.xml` | None | Audit's smallest fix (route writes via owning services, move crypto/storage to shared packages, ArchUnit guard) not started |
| Opus | P2-6 | Authorization is coarse and lives only in controllers | P2 | security | PRODUCT_DECISION_REQUIRED | `@PreAuthorize` only on channel writes, user create, courier config writes, two `MarketplaceController` credential endpoints, and 5 of 46 `MyntraController` mappings; none on inventory, warehouse, product, order, bulk-cancel or mapping endpoints | None for MEMBER restrictions | Audit says decide the permission matrix first; none exists in code or docs. Same decision as F-56 |
| Opus | P2-7 | Session and authentication hardening | P2 | identity | PARTIALLY_FIXED | Cookie `secure` configurable and forced in prod (`application-prod.yml`, `ProductionSafetyValidator`); V14 `family_id`; `IdentityService.refresh` claims atomically (`claimActiveForRotation`) and revokes family on reuse (`RefreshTokenFamilyService`, REQUIRES_NEW); `LoginAttemptGuard` per-email throttle | `RefreshCookiesTest`, `RefreshTokenConcurrencyFlowTest`, `LoginThrottleFlowTest`, `LoginAttemptGuardTest` | `AccountStatus` has only ACTIVE and there is no deactivate-member API, so offboarding is impossible and status checks are effectively dead; tenant status not checked on refresh; throttle is per email only (no per-IP), in-memory, and `/register` is not throttled |
| Opus | P2-8 | Credential encryption design limits rotation | P2 | shipping / crypto | OPEN | `CredentialCipher` unchanged apart from a 32-byte passphrase minimum and banned dev defaults; key still `SHA-256(passphrase)`; ciphertext `base64(iv‖ct)` with no version prefix, AAD or previous-key decrypt | `CredentialCipherTest` has no rotation/AAD cases | All audit rotation items outstanding (base64 32-byte key, `v1:` prefix, tenant/connection AAD, dual-key decrypt) |
| Opus | P2-9 | Query efficiency: N+1 lookups on every list endpoint, plus a missing index | P2 | order / fulfillment / inventory | PARTIALLY_FIXED | Fulfillment `warehouseId` filter now in JPQL (`FulfillmentRepository.search`, `EXISTS`) so paging/totals correct; V18 adds `idx_order_items_tenant_warehouse` and `idx_shipments_tenant_tracking`; order search filters before paging | `FulfillmentFlowTest` (warehouse filter), `OrderOpsFlowTest` | `OrderOpsHooksImpl.enrichSummaries` still queries per order; `FulfillmentService.toSummary` still calls `orders.get()` per row; inventory list per-id caches; no `(tenant_id, reference_id, status)` index on `inventory_reservations`; no query-count test |
| Opus | P2-10 | No application logging or correlation | P2 | web / observability | PARTIALLY_FIXED | `ApiExceptionHandler.handleUnexpected` logs 5xx with request id and path; `RequestIdFilter` sets/echoes `X-Request-Id`; `docs/operations.md` observability baseline | `ErrorContractFlowTest` (request id in error bodies) | No MDC (tenant/user); no logging at provider calls or sync completion; `OrderService.bulkAction` returns "Unexpected error" without logging; the only `Logger` is in `ApiExceptionHandler` |
| Opus | P2-11 | Single-instance assumptions | P2 | ops | DEFERRED | `docs/operations.md` "Single-instance assumptions" lists `LoginAttemptGuard`, `MyntraRateLimiter`, `MyntraTokenManager`, local file storage; sync leases, Tag Loop and inventory locks are DB-based | None | Meets the audit's "document the constraint" option; run one replica. Token renewal is a JVM lock; rate limits per node; labels and workbooks on local volume (`LocalFileLabelStorage`) |
| Opus | P2-12 | The exception mapping hides real causes | P2 | web | PARTIALLY_FIXED | `ApiExceptionHandler.handleLockConflict` maps optimistic/pessimistic lock failures to 409 | `ErrorContractFlowTest` (general contract) | Every `DataIntegrityViolationException` is still "A record with those details already exists" (no duplicate / CHECK / FK split); `UnexpectedRollbackException` not mapped (500); no test of the lock-to-409 handler mapping itself |
| Opus | P3-1 | Every new entity insert runs `merge`, and some `try/catch` blocks around `save` are dead code | P3 | persistence | OPEN | No `Persistable`/`isNew`; `OrderService.createInternal` still catches `DataIntegrityViolationException` around `save`/`saveAll` without flush; `FulfillmentService.dispatch` same around `shipments.save` | None | Hygiene only; dispatch is protected by the package lock and `existsByPackageId` |
| Opus | P3-2 | DRY: copy-pasted helpers and number generators | P3 | multiple | OPEN | `Math.random()` still used in `OrderService`, `FulfillmentService`, `FulfillmentBatchService`, `ReturnService`; the `FulfillmentService` `substring(0, Math.min(40, 20))` crash was fixed under F-02 (`truncatePackageReference`), but the `Math.random()` use remains | None | Duplicated helpers remain; order-number collisions surface as a misleading 409 |
| Opus | P3-3 | The tag-loop "processing lock" does not exclude concurrent requests | P3 | marketplace / tagloops | FIXED_AND_VERIFIED | `TagLoopJobRepository.findByIdAndTenantIdAndChannelConnectionIdForUpdate` (`PESSIMISTIC_WRITE`); `requireJobForUpdate` on every mutating path | `TagLoopLifecycleIntegrityFlowTest` (concurrent complete → exactly one success; concurrent value claim → one assignment) | `processingLockToken` fields are vestigial; DB row lock is the real mechanism |
| Opus | P3-4 | `picklistHtml` likely drops its activity event | P3 | orderops | OPEN | `FulfillmentBatchService.picklistHtml` still `@Transactional(readOnly = true)` and self-invokes `picklist()` which records `PICKLIST_GENERATED`; `picklist()` still sums ordered (not outstanding) quantity | `OrderOpsFlowTest` checks picklist HTML/totals only | No test asserts the activity event or outstanding quantities (related: F-38) |
| Opus | P3-5 | Exceptions swallowed inside transactional methods | P3 | order / orderops | OPEN | `OrderOpsHooksImpl.enrichSummaries` catches `RuntimeException` around `warehouses.get`; `OrderService.toSummary` has `catch (RuntimeException ignored)` | None | Latent rollback-only risk remains |
| Opus | P3-6 | Schema and migration hygiene | P3 | db | DEFERRED | Redundant `idx_skus_tenant_code` (V3) and misnamed `idx_returns_warehouse_created` (V8) unchanged; V14–V18 are single-purpose | `FlywayMigrationFlowTest` (asserts version 18) | Subjective per the audit; no cleanup migration |
| Opus | P3-7 | FKs are not tenant-composite | P3 | db | DEFERRED | No composite `(tenant_id, id)` FKs in V1–V18 | None | Defence in depth only; tenant scoping is at service level |
| Opus | P3-8 | Deactivation and archiving rules are inconsistent | P3 | inventory / warehouse | PARTIALLY_FIXED | `InventoryService.restock` and `writeOff` pass `allowArchivedSku=true` | `ReturnIntegrityTest` (archived SKU restock), `InventoryRestockTest`, `InventoryIntegrityTest` | `applyOnHand` still requires an active warehouse and `ReturnService.inspect` requires an active receiving warehouse; `WarehouseService.updateStatus` still allows deactivating a warehouse that holds stock/reservations |
| Opus | P3-9a | Smaller items: `OrderService` (~800 lines) mixes lifecycle, bulk, preview and CSV export | P3 | order | DEFERRED | `OrderService.java` ~828 lines, bulk/preview/export still inside | None | Subjective; extraction of `OrderBulkService` not started |
| Opus | P3-9b | Smaller items: `@Lazy OrderService self` and inline fully qualified names | P3 | order | DEFERRED | `@Lazy OrderService self` and inline qualified names still present | None | Style only |
| Opus | P3-9c | Smaller items: CSV export does not escape leading `=`, `+`, `-`, `@` | P3 | order | OPEN | `OrderService.bulkAction` EXPORT branch concatenates `externalOrderId` / `internalOrderNumber` raw; frontend downloads as `text/csv` | None | Formula/CSV injection from marketplace-supplied ids; security-relevant. Same as F-53 |
| Opus | P3-9d | Smaller items: `PasswordRules` limits by characters, but bcrypt truncates at 72 bytes | P3 | identity | OPEN | `PasswordRules.isAcceptable` checks `length() <= 72` (characters) | `PasswordRulesTest` covers 72 ASCII characters only | Multibyte passwords can exceed 72 bytes; behaviour of the current Spring Security bcrypt encoder on over-length input was not verified |

---

## 5. Fable / QA audit (`docs/kainazi-one-qa-audit.md`)

Same path conventions. "Not run by reviewer" means the evidence is a committed spec/test that the reviewer read but did not execute.

### 5.1 P1 — F-01..F-10 (all REPRODUCED in the audit)

| Source | ID | Title | Severity | Module | Status | Evidence | Regression test | Remaining limitation / decision |
|---|---|---|---|---|---|---|---|---|
| Fable | F-01 | Any server error, unknown URL or wrong HTTP method is returned as `401 Authentication required` | P1 | Platform | FIXED_AND_VERIFIED | `SecurityConfig` permits `/error`; `ApiExceptionHandler` has catch-all and 404/405/409/413 handlers | `ErrorContractFlowTest`; frontend `auth.interceptor.spec.ts`, `api-error.spec.ts` | None |
| Fable | F-02 | Creating a package without typing a reference crashes (the UI default) | P1 | Packing | FIXED_AND_VERIFIED | `FulfillmentService.truncatePackageReference` (package-private, null/blank → `PKG`, longer than 40 → cut to 40) replaces the unsafe `substring(0, Math.min(40, 20))` in `createPackage`; `createPackage` also returns 400 for a blank or >40-character explicit reference. Committed in `764102a`. | `PackageReferenceTest` (short, long, blank/null inputs) | Test is unit-level on the helper (the exact expression that crashed). No HTTP test creates a package with a blank reference; the wiring is verified by reading the code only. `SellerWorkflowValidationTest` still passes an explicit reference |
| Fable | F-03 | A second fulfillment for the same order is always rejected | P1 | Fulfillment | FIXED_AND_VERIFIED | Root cause: `FulfillmentService.create` always called `orders.markProcessing`, which returns 409 unless the order is CONFIRMED, so a second fulfillment on a PROCESSING order never reached the outstanding-quantity logic. Fix: `markProcessing` is now called only when `order.status() == CONFIRMED`. Outstanding quantity comes from `FulfillmentItemRepository.sumRequestedForOrderItem` (excludes CANCELLED fulfillments). Committed in `764102a`. | `FulfillmentFlowTest.allowsSecondFulfillmentForOutstandingQuantityAfterPartialWave` (order of 4: wave of 2 → order PROCESSING → second wave of 2 returns 201 → a further default `{}` fulfillment returns 409) | Only quantities still *outstanding* can be fulfilled; a short pick does not free outstanding quantity (see F-04), so a short-picked remainder cannot be re-fulfilled. Test covers quantity-limited waves, not a second wave on a PARTIALLY_FULFILLED order or concurrent creation (concurrent create is covered by `FulfillmentLifecycleConcurrencyFlowTest`) |
| Fable | F-04 | A short pick permanently strands the unpicked quantity; the only exit is cancelling a partly shipped order | P1 | Picking | PRODUCT_DECISION_REQUIRED | Documented known limitation in `ARCHITECTURE.md` (~line 441): "Short-picked quantities remain reserved until order cancel releases remaining ACTIVE reservations." `sumRequestedForOrderItem` still counts requested (not picked) quantity, so a short pick does not free outstanding quantity. No single-fulfillment cancel (see P1-3). Order cancel does cancel open fulfillments (`OrderFulfillmentHooksImpl`) | `SellerWorkflowValidationTest` short-picks Jeans 1 of 2, asserts a second fulfillment returns 409, then cancels the order and checks remaining reservation release via balances + integrity SQL | Needs an owner decision: auto-release the shortfall, allow residual fulfillment waves, or keep reserved-until-cancel. F-03 is now fixed, so a residual wave is technically possible once outstanding quantity is freed; the decision is whether and how. **Unresolved P1-band item (behaviour documented, not fixed)** |
| Fable | F-05 | "Assign warehouse" on a confirmed order leaves the reservation in the old warehouse and blocks dispatch | P1 | Bulk operations | FIXED_AND_VERIFIED | `OrderOpsHooksImpl.assertWarehouseAssignable` (NEW/ON_HOLD only; no active reservations; no open fulfillment) | `OrderLifecycleConcurrencyFlowTest` | Fixed by refusing, not by moving reservations |
| Fable | F-06 | Order total ignores line discount and line tax; the UI preview shows a different number | P1 | Orders | FIXED_AND_VERIFIED | `OrderService.createInternal` accumulates `itemsTotal` = Σ `OrderMoney.lineTotal` (gross − line discount + line tax) and passes it to `OrderMoney.orderTotal` with the order-level discount/tax/shipping; `subtotal` stays Σ gross. Committed in `764102a`. | `OrderServiceTest.orderTotalIncludesLineDiscountAndTax` (drives `createInternal`: 2×100, discount 10, tax 5, shipping 20 → subtotal 200.00, total 215.00); `OrderMoneyTest.orderTotalReflectsLineDiscountAndTax` (helper) | `OrderServiceTest` is a mocked-repository unit test, not an HTTP/DB test. `SellerWorkflowValidationTest` uses zero line discount/tax and does not assert `totalAmount`. Frontend preview parity not re-checked |
| Fable | F-07 | Concurrent return inspections restock the same units several times | P1 | Returns | FIXED_NOT_FULLY_VERIFIED | `ReturnService.inspect` uses `requireReturnForUpdate`; `SalesReturn` `@Version` (V17); restock idempotent via `returnId:itemId` unique key (V17) | `ReturnIntegrityTest` (sequential re-inspect; `concurrentCompletionIsSafe`) | No test runs two **parallel inspections** |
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
| Fable | F-15 | Row overrides are not validated | P2 | Tag Loops | OPEN | `AssignRequest.rowOverrides` is `List<RowAssignment>` without `@Valid`; unknown row ids not rejected | None | Whitespace override, null `tagLoop` (NPE) and over-length value not rejected cleanly |
| Fable | F-16 | Uploads above 1 MB are rejected although the feature allows 5 MB | P2 | Tag Loops | FIXED_NOT_FULLY_VERIFIED | `application.yml` multipart 5 MB; handler returns 413 for `MaxUploadSizeExceededException` | Frontend spec covers 413 | No backend test uploads a file between 1 MB and 5 MB |
| Fable | F-17 | The MOCK marketplace adapter shares seeded orders across tenants | P2 | Security | FIXED_AND_VERIFIED | `MockMarketplaceAdapter` keyed tenant:connection:order, bounded, disabled by default (`kainazi.marketplace.mock.enabled=false`) | `MockMarketplaceAdapterTest` | MOCK must be explicitly enabled; tests enable it |
| Fable | F-18 | Refresh-token rotation is not atomic and reuse does not revoke the session family | P2 | Security | FIXED_AND_VERIFIED | `claimActiveForRotation`; token family (V14); family revoked on reuse after grace | `RefreshTokenConcurrencyFlowTest` | Family revoke only after a configurable grace period |
| Fable | F-19 | No login throttling; refresh cookie is never marked `Secure` | P2 | Security | FIXED_NOT_FULLY_VERIFIED | `LoginAttemptGuard`; `application-prod.yml` `refresh-cookie-secure: true` | `LoginThrottleFlowTest`, `RefreshCookiesTest` | Throttle is per email hash only (no per-IP) and in-memory; non-prod default is `false` |
| Fable | F-20 | Myntra connection base URLs accept internal hosts by default | P2 | Security | FIXED_AND_VERIFIED | `MyntraUrlSafety` allowlist + private/loopback/link-local check after DNS, rechecked per request | `MyntraUrlSafetyTest` | None |
| Fable | F-21 | Myntra callbacks: open on Mockify without a key, stored twice, never processed | P2 | Marketplace | PARTIALLY_FIXED | `MyntraCallbackAuth` rejects missing key in all environments; duplicates return `DUPLICATE` | `MyntraCallbackAuthTest` | Captured callbacks are still stored raw and never become order/cancel/return actions |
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
| Fable | F-36 | Myntra accept/reject/cancel/ready-to-dispatch are not connected to internal orders | P2 | Marketplace | PARTIALLY_FIXED | `MyntraOperationsService.applyLinkedAccept` (confirms), `applyLinkedReject` (cancels); RTD documented as intentionally not linked | `MyntraMarketplaceFlowTest` (not itemised by reviewer) | `cancelItems` and RTD not linked; `dispatch` never calls Myntra. Not validated against production Myntra |
| Fable | F-37 | A sync operation left in PROCESSING can never be retried | P2 | Marketplace | FIXED_AND_VERIFIED | `MarketplaceSyncTx` 15-minute lease, `expireAbandonedLease` | `MarketplaceReliabilityTest.abandonedLeaseRecoveryAndExclusiveOwnership` | Reclaim needs an explicit retry; no automatic scheduler (see P1-4) |
| Fable | F-38 | Picklists include cancelled, already dispatched and unconfirmed orders | P2 | Batches | OPEN | `FulfillmentBatchService.picklist` still sums every line; `pickStatus` hard-coded `"PENDING"` | None | Quantities still wrong |
| Fable | F-39 | The "Printable picklist" link returns 401 | P2 | Batches | OPEN | `batch-detail.html` still uses a plain `<a [href]>` to a protected API URL | None | Link carries no Authorization header (same as A-07) |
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
| Fable | F-47 | Batch lifecycle has no checks | P3 | Batches | OPEN | `FulfillmentBatchService.complete` unchanged | None | Empty/unfulfilled batches can still be completed |
| Fable | F-48 | Order timeline: duplicate events and invalid JSON metadata | P3 | Orders | OPEN | `OrderService.bulkAction` still records `ORDER_ADDED_TO_BATCH` after `enroll` already does; `OrderActivityService.escape` escapes only `\` and `"` | None | Duplicate events and unescaped control characters remain |
| Fable | F-49 | Fulfillment list: warehouse filter applied after paging | P3 | Fulfillment | FIXED_AND_VERIFIED | Filter moved into repository query | `FulfillmentFlowTest` (filtered paging) | None |
| Fable | F-50 | SKUs of an archived product stay active and orderable | P3 | Catalog | OPEN | `ProductService.archiveProduct` does not cascade | None | Orders still accepted for those SKUs |
| Fable | F-51 | Manual orders accepted on inactive channel connections | P3 | Orders | OPEN | `createInternal` does not check ACTIVE | None | Still accepted |
| Fable | F-52 | Stock movements: no duplicate protection and loose number handling | P3 | Inventory | PARTIALLY_FIXED | `@Max(MAX_QUANTITY)` on DTOs; idempotency key for write-off and returns (V17) | `InventoryIntegrityTest` | Manual receipts stay repeatable on purpose (decision recorded in migration comment); fractional `1.9` coercion not addressed or tested |
| Fable | F-53 | Bulk export CSV is not escaped | P3 | Orders | OPEN | `OrderService.bulkAction` export concatenates raw strings | None | CSV/formula injection remains (same as P3-9c) |
| Fable | F-54 | Myntra bookkeeping inaccuracies | P3 | Marketplace | OPEN | `MyntraPacketRef.advance` overwrites status unconditionally; `eventTime` still in `idempotencyKey`; `RETRY_SCHEDULED` without scheduler | None | Packet status can regress; duplicate upstream call with explicit `eventTime` |
| Fable | F-55 | Minor tenant-boundary gaps | P3 | Security | OPEN | `OrderExceptionService.create` does not validate `channelConnectionId`; `removeOrder` records activity for non-members; `dispatch` checks `existsByPackageId` before tenant | None | All three still present |
| Fable | F-56 | MEMBER role can perform destructive operations (decision needed) | P3 | Security | PRODUCT_DECISION_REQUIRED | No `@PreAuthorize` on inventory, order, product or warehouse endpoints; `ARCHITECTURE.md` says owner and member share inventory operations | None | Owner must decide the role matrix (same as P2-6) |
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
| Astra | A-05 | Inventory / Balances and movement history — a failed filter can display old rows as the new answer | High | Inventory, Products, Warehouses | PARTIALLY_FIXED | `inventory-list.ts` and `inventory-movements.ts` null the page on failure, Retry button, "Applied:" label | spec "does not present stale balances after a failed query" | `product-list.*` and `warehouse-list.*` still show stale rows after a failed reload; applied label shows raw UUIDs |
| Astra | A-06 | Batches, Exceptions and Marketplace history — records after the first page are unreachable from the queue | High | Orders ops / Marketplace | PARTIALLY_FIXED | `exception-list.html` total, "page x of y", Previous/Next; fulfillment and shipping lists paged | No exception-list spec | `batch-list.html` has no total/pager; `marketplace-ops.ts` loads first 20 syncs/events only |
| Astra | A-07 | Batches / Printable picklist; Myntra / Packet documents — output actions do not deliver what their labels promise | High | Orders ops / Marketplace | OPEN | `batch-detail.html` still plain `[href]` link; `myntra-detail.html` still "Download invoice" / "Download shipping label" | None | No authenticated blob fetch for picklist; no print/reprint for Myntra documents (same as F-39) |
| Astra | A-08 | Stock, reservations, manual orders and batch assembly — users must know database IDs, yet some valid choices cannot be selected | High | Inventory, Orders, Batches | OPEN | `inventory-list.html` "Optional UUID"; `batch-detail.html` "uuid,uuid"; forms still `searchSkus('', 0, 100)` | None | SKUs beyond the first 100 unselectable; no lookup by SKU/barcode/order number/batch number/warehouse code; likely needs backend lookup endpoints |
| Astra | A-09 | Myntra / Inventory updates and ready-to-dispatch — partially entered lines silently disappear | High | Marketplace / Myntra | FIXED_NOT_FULLY_VERIFIED | `myntra-detail.ts` `partialIndexes` blocks submit with an "incomplete" error for RTD and inventory rows | `myntra-detail.spec.ts` RTD cases | No dedicated spec for partial inventory rows; no per-row marking or provider-outcome receipt |
| Astra | A-10 | Myntra / Environment and connection health — "not known" is interpreted as both test mode and missing credentials | High | Marketplace / Myntra | OPEN | `myntra-detail.html` still `credentials()?.environment \|\| 'unknown'`; `isMockify` defaults to MOCKIFY when credentials absent | None | Environment not exposed separately from owner-only credentials; likely a backend change |
| Astra | A-11 | Orders / Filters and selection — filter chips can describe a queue that is not on screen | High | Orders | PARTIALLY_FIXED | `order-list.ts` `appliedFilters` snapshot, chips read applied values, "drafts not applied" note | `order-list.spec.ts` "distinguishes applied filters from drafts" | Applied query/page not in URL (only `?status=`); selection cleared per load; pager re-reads draft fields |
| Astra | A-12 | Shared buttons / Orders bulk bar and Myntra section switching — primary, secondary and destructive buttons look identical | High | Shared styles / Orders / Myntra | OPEN | `_utilities.scss` `button:not(...)` rule still outranks `button.secondary`; Myntra tab uses `[class.secondary]` without `aria-current` | None | Specificity bug unfixed; nine same-looking bulk-bar buttons; cancel not isolated |
| Astra | A-13 | Orders / SLA and exception triage — the most urgent rows don't stand out | High | Orders / Shared badges | OPEN | `status-badge.ts` has no OVERDUE/DUE_SOON mapping; `order-list.html` shows raw `slaDeadline` | None | No relative-time text or urgency styling |
| Astra | A-14 | Home and navigation / Starting a shift — the landing page is account administration | Medium | Home / Shell | PARTIALLY_FIXED | `features/home` "Work queues" card with counts and links (`workQueues()`) | `home.spec.ts` "renders work queues…", "does not keep queues after a failed reload" | Still identity-first; queues are tenant-wide not warehouse-scoped; no resumable tag jobs. Landing-page scope is partly a product decision |
| Astra | A-15 | Order details / Daily decisions are below the evidence trail | Medium | Orders | OPEN | `order-detail.html` still generic "Order details" title and both "Open fulfillment" and "Fulfill" | None | No restructure in J/K/L |
| Astra | A-16 | Exceptions and batches / Creation, filtering and resolution lack context | Medium | Orders ops | PARTIALLY_FIXED | `exception-list.html` source reference, order link, category filter, URL-persisted filters | None found | Resolve still sends "Resolved from queue"; batch-list Warehouse (create) beside Status (filter) |
| Astra | A-17 | Tag Loops / Resume, review and manual portal handoff — the "stepper" does not guide the work | Medium | Marketplace / Tag Loops | PARTIALLY_FIXED | `canGenerateNow`, `canAssignNow`, `canDownloadNow` gating | `tag-loop-workflow.spec.ts` | Stepper still non-interactive; all sections render; no resume-to-step; portal-upload semantics are partly a product decision |
| Astra | A-18 | Shipping, Channels and courier setup / Recognition gives way to technical recall | Medium | Shipping / Channels | PARTIALLY_FIXED | `shipment-list.html` "Shipment ref or AWB" search and booking-status filter | `shipment-list.spec.ts` "searches by AWB and booking status via backend filters" | `channel-detail.html` still "Credentials JSON" and names `KAINAZI_SECRETS_KEY`; courier form JSON textarea; no safe connection test |
| Astra | A-19 | Shared AppShell / Mobile and tablet keyboard navigation — focus enters invisible or covered UI | High | Shell | FIXED_NOT_FULLY_VERIFIED | `shared/app-shell.*` skip link, drawer `inert`/`aria-hidden`, focus to Close, Tab trap, Escape/backdrop restore, `#main-content` focus on route change; `docs/accessibility.md` | App-shell specs (drawer focus, Escape, Tab) | No browser or screen-reader run at 390 px; focus lands on `main` not the heading; specs do not exercise CSS |
| Astra | A-20 | Orders and Inventory / Narrow-screen tables hide the information needed for the decision | High | Orders, Inventory, Shipping, Returns, Exceptions | PARTIALLY_FIXED | `_utilities.scss` `.col-secondary` (hidden ≤960 px) and `.col-tertiary` (≤640 px); priority columns marked in order and inventory lists | None possible in JSDOM | Unverified at 1440/768/390 px; no compact phone summary |
| Astra | A-21 | Repeated entry fields / Picking, returns receiving and tag assignments — controls lack row-specific accessible names | High | Fulfillment, Returns, Tag Loops | PARTIALLY_FIXED | Pick, return-receive and tag-assignment inputs carry row-specific `aria-label`/`sr-only` labels | Component specs where present | Names use UUIDs not SKU/product; no focus advance after save; Myntra rows generic (admitted in `docs/accessibility.md`) |
| Astra | A-22 | Shared controls and status text / Contrast drops in interactive and warning states | Medium | Shared styles | FIXED_NOT_FULLY_VERIFIED | `_tokens.scss` `--accent-hover` #0b5f59, `--warning` #92400e, `--border-strong` #8b96a5; `_base.scss` `:focus-visible` outline. Reviewer's calculation: 7.51:1, 6.19:1, 3.00:1, 5.47:1 | None (calculation only; no contrast test in CI) | Downgraded from the reviewer's "verified" because evidence is a manual calculation; disabled buttons (opacity 0.55) and other states not audited |
| Astra | A-23 | Manual order and stock entry / Validation identifies a form, not the correction | Medium | Orders / Inventory | OPEN | `order-validation.ts` returns one string at a time; stock confirm "Issue N units from inventory?" without SKU/warehouse | None | No per-field errors, no focus on first invalid control, no movement receipt |
| Astra | A-24 | Empty, loading and failure messages — "No work" is confused with "not loaded" or "no match" | Medium | Tag Loops, Products, Inventory, Login | PARTIALLY_FIXED | Inventory, Exceptions, Shipping, Fulfillment say "for these filters" and offer Retry | Fulfillment and Shipping specs (failure, filtered-zero) | `tag-loop-workflow.html` "No Tag Loop jobs yet" while loading/failed; `product-list.html` "Create your first product" on filtered zero; `login.ts` generic message for every error |
| Astra | A-25 | Success and failure after actions / Recovery can encourage a duplicate attempt | Medium | Orders, Tag Loops, Fulfillment | PARTIALLY_FIXED | Tag Loops `parseApiError`; fulfillment detail "saved, but the screen could not refresh" warning | Tag-loop spec "reports refresh failure after successful mutation without undoing success" | `order-detail.ts` `run()` still does mutation and history reload in one try block |
| Astra | A-26 | Top-10 #1: Make pick and dispatch commit exactly what the worker sees | High (rank 1) | Fulfillment | FIXED_NOT_FULLY_VERIFIED | See A-01, A-02 | See A-01, A-02 | SKU/location-first pick tasks not done |
| Astra | A-27 | Top-10 #2: Make the physical tag roll, saved assignments and Excel file agree | High (rank 2) | Tag Loops | PARTIALLY_FIXED | See A-03 | See A-03 | No mapping preview or revision identity; portal handoff vs local completion not separated |
| Astra | A-28 | Top-10 #3: Make bulk work safe to review and easy to recover | High (rank 3) | Orders | PARTIALLY_FIXED | See A-04, A-11 | See A-04, A-11 | Order numbers not shown in review; partial-success handling not verified |
| Astra | A-29 | Top-10 #4: Search or scan the identifiers a seller actually has | High (rank 4) | Cross-module | PARTIALLY_FIXED | AWB/reference search for shipments; order list `q` search | `shipment-list.spec.ts` | Open for the 101st SKU, batch number, warehouse code, UUID filters (A-08) |
| Astra | A-30 | Top-10 #5: Make stock trustworthy under failure | High (rank 5) | Inventory | PARTIALLY_FIXED | See A-05 | See A-05 | No before/after stock receipt; Products and Warehouses still stale |
| Astra | A-31 | Top-10 #6: Let staff finish and hand over the entire queue | High (rank 6) | Orders ops / Marketplace | PARTIALLY_FIXED | See A-06, A-16 | See A-06, A-16 | Batches and marketplace events not paged; no resolution notes |
| Astra | A-32 | Top-10 #7: Deliver printable documents at the packing station | High (rank 7) | Batches / Myntra / Shipping | OPEN | See A-07 | None | Shipping's blob download is the existing precedent |
| Astra | A-33 | Top-10 #8: Start the shift with an actionable work queue | High (rank 8) | Home | PARTIALLY_FIXED | See A-14 | See A-14 | Not warehouse-scoped; no local-time deadline; no resumable tag jobs |
| Astra | A-34 | Top-10 #9: Make the Myntra console distinguish ready, incomplete and unknown | High (rank 9) | Marketplace / Myntra | PARTIALLY_FIXED | A-09 done; A-10 open | See A-09 | Environment still inferred from credential visibility; no seller-language outcome summary |
| Astra | A-35 | Top-10 #10: Design the narrow-screen and keyboard workflow around the decision, not the desktop table | High (rank 10) | Shell / Tables / Styles | PARTIALLY_FIXED | A-19, A-20, A-21, A-22 addressed in part | See A-19..A-22 | A-12 (button hierarchy) open; phone and keyboard checks not run |

---

## 7. Unresolved P0 / P1

### 7.1 P0

**None unresolved.** Both Opus P0 findings (P0-1 secrets fail-open, P0-2 reservation double-decrement) are `FIXED_AND_VERIFIED`. Fable and Astra raised no P0. Re-verified by the 2026-12-13 full backend suite (232 tests, BUILD SUCCESS) against Assignment N (committed as `764102a`).

### 7.2 P1-band items that are not closed

**No Fable P1 is OPEN.** Two P1-band items remain unresolved:

| Source | ID | Title | Status | Why it is unresolved |
|---|---|---|---|---|
| Fable | F-04 | A short pick permanently strands the unpicked quantity | PRODUCT_DECISION_REQUIRED | Documented limitation in `ARCHITECTURE.md`; the remainder stays reserved until order cancel and a short pick does not free outstanding quantity. Needs an owner decision (auto-release vs residual fulfillment wave vs keep). F-03 now allows later waves, so the choice is no longer blocked by engineering |
| Opus | P1-3 | Fulfillments can never be cancelled, and order cancellation does not cascade | PARTIALLY_FIXED | Order-cancel cascade done; no single-fulfillment cancel |

### 7.3 P1 closed by Assignment N, or closed but thinly verified (do not treat as fully proven)

| Source | ID | Status | Gap |
|---|---|---|---|
| Fable | F-02 | FIXED_AND_VERIFIED | Unit test on the helper only; no HTTP test with a blank reference; committed in `764102a` |
| Fable | F-03 | FIXED_AND_VERIFIED | One integration test (partial wave then second wave); short-picked remainder still not re-fulfillable (F-04); committed in `764102a` |
| Fable | F-06 | FIXED_AND_VERIFIED | Mocked-repository unit test of `createInternal`; no end-to-end total assertion; committed in `764102a` |
| Fable | F-10 | FIXED_NOT_FULLY_VERIFIED | One numeric-cell test; Excel precision (~15 digits), leading zeros, text cells holding sci-notation, and trailing-zero decimals remain edge cases; committed in `764102a` |
| Opus | P1-1 | FIXED_NOT_FULLY_VERIFIED | No parallel-inspect test; no parallel pick/pack test; no `@Version` on fulfillment aggregates |
| Fable | F-07 | FIXED_NOT_FULLY_VERIFIED | Same: parallel inspection not tested |

### 7.4 UX "High" items still OPEN (not P-levels; listed so they are not lost)

A-07 (picklist and Myntra document actions; also F-39), A-08 (database IDs / 100-SKU cap), A-10 (Myntra environment ambiguity), A-12 (button hierarchy), A-13 (SLA urgency). Partial: A-05, A-06, A-11, A-20, A-21.

### 7.5 Reconciling with the Assignment A–M narrative

The Assignment A–M narrative mentioned multi-package fulfillment, short-pick handling and order money. At `b3d15d7` only the order-cancel cascade (F-23/P1-3), the warehouse-assignment guard (F-05/P1-2) and the money *helpers* existed. F-02, F-03, F-06 and F-10 were fixed in Assignment N and are committed at `764102a`. F-04 should not be reported as closed.

---

## 8. Product decisions still required

| ID(s) | Decision needed | Current behaviour | Options |
|---|---|---|---|
| F-22 | May an `ON_HOLD` order be confirmed directly, or must it be reopened to NEW first? | `ON_HOLD→CONFIRMED` is allowed and documented as intentional in `ARCHITECTURE.md`; tests assert it. `SellerWorkflowValidationTest` itself uses hold → reopen → confirm | Keep (record the owner's sign-off) or remove the transition and add a regression test |
| F-56 / P2-6 | What may a MEMBER do? | No `@PreAuthorize` on inventory (write-off), warehouse (deactivate), product or order (bulk cancel) endpoints. A MEMBER wrote off 50 units, deactivated a warehouse and bulk-cancelled an order in the audit | Define an OWNER/MEMBER matrix per endpoint, then add checks and tests; or accept and document |
| P2-6 (related) | Should destructive/financial operations get a separate role or approval step? | Not designed | Owner decision |
| F-04 / P1-3 | **Required.** Should unpicked quantity after a short pick be auto-released, offered as a residual fulfillment wave, or stay reserved until order cancel? | Remains reserved until order cancel (documented in `ARCHITECTURE.md`); short pick does not free outstanding quantity | Add single-fulfillment cancel and/or release-remainder; decide sequence with F-03 |
| F-03 (resolved in engineering; confirm intent) | Are split shipments expected as separate fulfillment waves for outstanding quantity as well as multiple packages in one fulfillment? | Second fulfillments are now allowed for outstanding quantity (`FulfillmentFlowTest.allowsSecondFulfillmentForOutstandingQuantityAfterPartialWave`) | Confirm this is the intended behaviour; no further engineering needed unless F-04 changes outstanding-quantity rules |
| F-52 | Should manual stock receipts be idempotent? | Intentionally repeatable (migration comment) | Keep, or require idempotency keys for manual receipts |
| F-36 | Should RTD and `cancelItems` be linked to internal orders? | Accept/reject are linked; RTD intentionally not; dispatch never calls Myntra | Owner/integration decision; cannot be validated without real Myntra |
| P2-11 | Single replica acceptable for launch? | Documented single-instance constraints | Accept for pilot, or invest in shared throttle/token state |
| A-14 / A-17 | Landing-page scope and meaning of "complete" for portal-uploaded Tag Loops | Work-queue card added; stepper not interactive | Product call, then UX work |
| P3-8 | Should warehouses with stock be deactivatable, and should returns restock into inactive warehouses? | Both refused/allowed inconsistently (see P3-8) | Pick one rule |

---

## 9. Items that depend on non-test evidence

- **Seller acceptance:** none exists for any row. No seller feedback was supplied to the reviewers, and none is claimed here.
- **Production Myntra:** every Myntra/marketplace row is validated only against MOCK adapters, the local Myntra test server (`MyntraTestServer`) and contract/unit tests. No production Myntra credentials, sandbox traffic or live callbacks were used. F-21, F-34, F-36 and F-54 in particular remain unproven against the real service.
- **Real-device UX:** A-19..A-21 and A-35 need a browser, keyboard-only and screen-reader pass at 1440 / 768 / 390 px.

See `docs/seller-workflow-validation.md` for the Assignment N end-to-end scenario and its limits.
