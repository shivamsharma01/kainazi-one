# Kainazi One — Independent Engineering Audit (Backend)

Audit date: 2026-12-12 · Commit audited: `a6d3fcb` · Scope: `backend/` (Java 21, Spring Boot 4.2, MySQL 8.4, Flyway V1–V13)

All findings come directly from the source code, migrations, configuration and tests. No other reviewer's output was read or used. I did not modify any code.

Path prefix used below: `…/one/` = `backend/src/main/java/com/kainazi/one/`

## Classification

| Label | Meaning |
|---|---|
| **Verified defect** | Shown by reading the code and the framework semantics (Spring transactions, Hibernate, InnoDB). I did not reproduce it at runtime unless stated. |
| **Potential risk** | Becomes a defect under a stated condition, for example misconfiguration, scale-out, or a future provider. |
| **Subjective** | A design or style preference. Reasonable engineers may disagree. |

| Priority | Meaning |
|---|---|
| **P0** | Blocks production. Can cause a cross-tenant compromise or silent, cumulative corruption of core data. |
| **P1** | Must fix before production. A verified consistency or reliability defect in a core flow. |
| **P2** | Fix soon. Hardening, reliability, performance, or a maintainability issue with demonstrated impact. |
| **P3** | Hygiene or long-term maintainability. |

---

## 1. Executive summary

The codebase has a sound base:

* Tenant scoping is applied consistently at the repository level (`findByIdAndTenantId` everywhere). The only unscoped `findById` calls are in identity and the Myntra callback authenticator, and both are justified.
* Inventory balances use `PESSIMISTIC_WRITE` together with DB `CHECK` constraints.
* Credentials are encrypted with AES-GCM.
* The Myntra HTTP transport is hardened: no redirects, bounded reads, an SSRF allow-list, and masked `toString`.
* `open-in-view` is disabled, and `ddl-auto=validate` runs on top of Flyway.

The main weakness is concurrency control on aggregates. `InventoryBalance` is the only entity with `@Version` or any row lock. Every other mutable aggregate is read, checked in Java, and written back with last-writer-wins semantics:

* `InventoryReservation`
* `SalesOrder`
* `Fulfillment` and `FulfillmentItem`
* `FulfillmentPackage`
* `SalesReturn` and `ReturnItem`
* `Shipment`

Ordinary double-submits can therefore corrupt reserved stock silently. Two more themes follow:

1. **Transaction boundaries around external I/O.** Some provider calls run inside DB transactions, and their failure bookkeeping is rolled back.
2. **Module boundaries that are documented but not enforced.** `ARCHITECTURE.md:10` says other modules call application services. In practice they reach into other modules' repositories, and one of these shortcuts has already produced a P1 defect.

---

## 2. Strengths worth keeping

* Tenant id always comes from the JWT (`JwtAuthenticationFilter` → `TenantContext`) and is never taken from request bodies.
* The mock inbound path explicitly ignores payload tenant fields (`MarketplaceInboundEventService.ingestMockEvent`).
* `InventoryBalanceRepository.findForUpdate` uses a pessimistic lock. Balance invariants are enforced twice: in `InventoryBalance.apply*` and in DB `CHECK` constraints (`V5__inventory.sql`).
* There is a unique *active* reservation per `(tenant, sku, warehouse, reference)`, implemented with a generated column (`V5__inventory.sql`, `active_ref`).
* `uk_shipments_package` makes double-dispatch of the same package fail at commit.
* `MyntraHttpTransport`: `Redirect.NEVER`, bounded response size, per-connection rate limiting. `MyntraCallbackAuth` uses a constant-time digest comparison. `MyntraCredentials.toString()` is masked.
* `ChannelConnection` uses `@DynamicUpdate`. Token rotation in `JpaMyntraCredentialStore` (`REQUIRES_NEW`) is therefore not overwritten by stale entity saves such as `markSync`.
* `MyntraOperationsService` is deliberately non-transactional, so HTTP calls do not hold DB connections. This is the right pattern, and the rest of the codebase should follow it.

---

## 3. Findings

### P0

#### P0-1 Secret configuration fails open: known JWT and encryption keys are shipped as defaults
* **Type:** Verified fail-open behaviour. Exploitation requires the environment variable to be missing in a deployed environment (potential risk).
* **Where:**
  * `backend/src/main/resources/application.yml` sets `kainazi.jwt.secret: ${KAINAZI_JWT_SECRET:local-dev-only-change-me-32bytes!!}` and `kainazi.secrets.encryption-key: ${KAINAZI_SECRETS_KEY:local-dev-only-shipping-secret-key!!}`. DB credentials also default.
  * `…/one/security/JwtService.java` (constructor) checks only `length >= 32`.
  * `…/one/shipping/CredentialCipher.java` (constructor) checks only `!isBlank()`.
* **Impact:** If one environment variable is missing, the application still starts with secrets that are public in the repository.
  * `JwtAuthenticationFilter` trusts the `tenantId` and `role` claims. Anyone can then mint an `OWNER` token for any tenant id, which is a full cross-tenant compromise.
  * Anyone with DB read access can decrypt every courier and Myntra credential.
* **Smallest fix:** Remove the defaults from the main `application.yml`, so a missing variable fails startup. Move the dev values to `application-local.yml` or a `local` profile. Optionally reject the known dev strings when the `local` profile is not active.

#### P0-2 Concurrent release or consume of the same reservation double-decrements `reserved_quantity`
* **Type:** Verified defect (code + InnoDB/Hibernate semantics).
* **Where:**
  * `…/one/inventory/InventoryService.java`:
    * `release` (l.173) and `releaseAllForReference` load the `InventoryReservation` without a lock and *before* locking the balance.
    * `releaseReservation` (l.286) then locks only the balance and trusts the stale reservation.
    * `consumeReservation` (l.236) follows the same pattern.
  * `…/one/inventory/InventoryReservation.java` has no `@Version`.
* **Scenario:** A user double-clicks **Cancel**, or a bulk cancel overlaps with a single cancel.
  1. Both transactions see the order as `CONFIRMED`.
  2. Both read the reservation as `ACTIVE`.
  3. Each locks the balance in turn and subtracts the reservation quantity.
  4. The second writes `RELEASED` over the first, so there is no conflict signal.
* **Dispatch scenario:** Two different packages of the same order and SKU are dispatched concurrently. B consumes from a stale reservation quantity and overwrites A's remaining quantity. The reservation row then stays `ACTIVE` with a quantity the balance no longer holds.
* **Impact:** `reserved_quantity` drops below the sum of the active reservations. The CHECK constraint only stops it going below zero. Consequences:
  * Available stock is overstated, which leads to overselling.
  * Other orders later fail to dispatch or release with 409 "Cannot deduct/release more than reserved".
  * There is no reconciliation tool to detect or repair this.
* **Smallest fix:**
  1. Add `InventoryReservationRepository.findForUpdate(...)` with `@Lock(PESSIMISTIC_WRITE)`.
  2. In `releaseReservation` and `consumeReservation`, lock the balance first, then re-read the reservation with that method and re-check `status == ACTIVE`. Keeping one lock order (balance → reservation) avoids deadlocks.
  3. Alternatively, add `@Version` to `InventoryReservation` (one migration) and map optimistic-lock failures to 409.
  4. Add a regression test that cancels the same order twice in parallel.

### P1

#### P1-1 Aggregates are not versioned or locked, so state-machine checks race (orders, fulfillments, returns)
* **Type:** Verified defect.
* **Where:** `@Version` exists only on `InventoryBalance`. `requireOrder`, `requireFulfillment`, `requirePackage` and `requireReturn` all use plain reads.
* **Concrete races:**
  * **Confirm vs cancel:** `OrderService.confirm` (l.291) and `OrderService.cancel` (l.343) both read `NEW`. Cancel from `NEW` does not release reservations (`OrderStatusTransitions.releasesReservationsOnCancel`). If cancel commits last, the order is `CANCELLED` while its reservations stay `ACTIVE`. That stock is stranded permanently, because no transition leads out of `CANCELLED`.
  * **Double restock:** `ReturnService.inspect` (l.335) guards with `item.getRestockedQuantity() > 0` (l.376) without a lock. Two concurrent inspections both pass and call `inventory.restock` twice, which inflates on-hand stock.
  * **Fulfillment over-allocation:** `FulfillmentService.create` (l.88) computes `remaining` from `sumRequestedForOrderItem` and then inserts, with no lock and no DB constraint. Two concurrent creations both allocate the full quantity.
  * **Lost updates on fulfillment items:** `FulfillmentService.dispatch` (l.357) and `addPackageItem` update `FulfillmentItem` counters read without a lock. Concurrent packing or dispatch of packages that share an item loses increments.
* **Smallest fix:**
  1. Add a `version BIGINT NOT NULL DEFAULT 0` column with `@Version` to `orders`, `fulfillments`, `fulfillment_items`, `packages`, `returns`, `return_items` and `shipments` (one migration).
  2. Map `ObjectOptimisticLockingFailureException` to HTTP 409 in `ApiExceptionHandler`.
  3. For `FulfillmentService.create`, lock the order row (`findByIdAndTenantId` with `PESSIMISTIC_WRITE`) before computing remaining quantities.

#### P1-2 `assignWarehouse` re-points lines of already-reserved orders, stranding stock and blocking dispatch
* **Type:** Verified defect.
* **Where:**
  * `…/one/orderops/OrderOpsHooksImpl.java#assignWarehouse` (l.98) allows every status except `CANCELLED` and `FULFILLED`. It writes `OrderItem.assignWarehouse` (unguarded setter, `…/one/order/OrderItem.java:155`) through `order`'s repositories directly.
  * Reachable from `OrderService.bulkAction` → `ASSIGN_WAREHOUSE`.
* **Impact:** For a `CONFIRMED`, `PROCESSING` or `PARTIALLY_FULFILLED` order:
  * The reservation stays at the old warehouse.
  * New fulfillments use the new warehouse.
  * `consumeReservation(sku, newWarehouse, orderRef)` returns 404 "Active reservation not found", so the order cannot be dispatched.
  * Stock at the old warehouse stays reserved until the order is cancelled.
  * Existing fulfillment items and pick tasks still point to the old warehouse.
* **Smallest fix:** Allow reassignment only for `NEW` and `ON_HOLD` orders, which have no reservations. Apply the same rule in `previewAssignWarehouse`. If reassignment of confirmed orders is needed, implement it in `OrderService` as release-then-reserve in one transaction. `orderops` should not mutate `order` entities.

#### P1-3 Fulfillments can never be cancelled, and order cancellation does not cascade
* **Type:** Verified defect / functional gap in the core flow.
* **Where:**
  * `FulfillmentStatusTransitions` allows `→ CANCELLED`, but no code path ever performs it. The only reference is a read in `FulfillmentService.dispatchedLinesForOrder`.
  * `OrderService.cancel` releases reservations but leaves fulfillments, pick tasks and packages open.
  * `FulfillmentItemRepository.sumRequestedForOrderItem` excludes `CANCELLED` fulfillments, but none ever exist.
* **Impact:**
  * Picking and packing continue on cancelled orders.
  * Dispatch then fails with a misleading 404, because the reservation was released.
  * A fulfillment created by mistake permanently consumes the order line's outstanding quantity. The line cannot be fulfilled again.
* **Smallest fix:**
  1. Add `FulfillmentService.cancel(fulfillmentId)` for fulfillments that are not dispatched.
  2. Have `OrderService.cancel` call it for every open fulfillment of the order. To avoid a dependency cycle, call it from the fulfillment side through a small hook, or invert the call.
  3. Reject `pick`, `createPackage` and `dispatch` when the parent order is `CANCELLED`.

#### P1-4 Sync operations stuck in `PROCESSING` block their idempotency key permanently
* **Type:** Verified defect (requires a crash, deploy, or kill during an upstream call).
* **Where:**
  * `…/one/marketplace/MarketplaceSyncService.java#begin` (l.70): an existing `PROCESSING` operation always returns 409, with no lease or age check.
  * Idempotency keys are deterministic, for example `"accept:" + sellerOrderId` in `MyntraOperationsService.acceptOrder`.
* **Impact:** After a JVM restart during a 30 s Myntra call, accepting, rejecting or doing RTD for that seller order is blocked until someone edits the database. `RETRY_SCHEDULED` is set (`MarketplaceSyncOperation.markFailed`), but nothing schedules a retry and there is no `next_retry_at`, so the status is misleading.
* **Smallest fix:** In `begin`, treat a `PROCESSING` operation whose `started_at` is older than a TTL (for example 2× read-timeout) as abandoned and start a new attempt. Rename `RETRY_SCHEDULED` to `FAILED_RETRYABLE`, or implement a scheduler.

### P2

#### P2-1 External I/O inside DB transactions, with failure bookkeeping rolled back
* **Type:** Verified defect.
* **Where:**
  * `…/one/shipping/ShippingService.java#book` (l.78, `@Transactional`): calls `provider.book(...)` while holding the transaction. On failure it saves `applyBookingFailure` and `audit.markFailure`, then throws `ApiException`, which rolls those writes back. `cancelBooking`, `generateLabel` and `syncTracking` share the pattern.
  * `…/one/marketplace/MarketplaceOrderIngestionService.java#importOrder` (l.53), `MarketplaceOutboundSyncService#pushInventory` (l.40) and `MarketplaceInboundEventService#processExisting` (l.169) run inside the caller's transaction.
    * `MarketplaceSyncService.complete`'s `noRollbackFor` does not help there, as its own Javadoc admits.
    * `markSync(FAILING)` and the `FAILED` attempt rows are lost.
    * A failed inbound event row is rolled back entirely, so it cannot be replayed.
* **Impact:**
  * No audit trail exists for failures.
  * A courier may book an AWB that has no local record, and a retry books it again. Today the providers are only `MANUAL` and `MOCK` (`V9__shipping.sql` CHECK), so this is latent.
  * DB connections are held during network calls.
* **Smallest fix:** Use the `MyntraOperationsService` pattern: no outer `@Transactional`. Commit `begin` and `PENDING` state first in its own transaction, call the provider, then commit success or failure in a separate transaction (`TransactionTemplate` with `REQUIRES_NEW`).

#### P2-2 Order reservations can be released or created through the generic inventory endpoints
* **Type:** Verified defect (authorization / invariant bypass).
* **Where:** `…/one/inventory/InventoryController.java` exposes `POST /api/inventory/reservations` and `/release` to any authenticated user. Order reservations use `referenceId = orderId.toString()` (`OrderService.reservationReference`).
* **Impact:**
  * Any member can release a confirmed order's reservation. That order then cannot be dispatched.
  * Any member can pre-reserve under an order's id. `confirm` then fails with "already reserved".
* **Smallest fix:** Give manual references a prefix (for example `MANUAL:`) and reject release or reserve requests whose reference does not carry it. Alternatively, remove the endpoints if they are not a product requirement.

#### P2-3 First-receipt race in `lockOrCreateBalance` cannot recover
* **Type:** Verified defect.
* **Where:** `…/one/inventory/InventoryService.java#lockOrCreateBalance` (l.386).
* **Detail:** The `DataIntegrityViolationException` from `saveAndFlush` passes through the repository's transactional proxy, which marks the participating transaction rollback-only. The failed entity also stays in the persistence context. The re-query in the `catch` block therefore ends in `UnexpectedRollbackException`, which returns HTTP 500.
* **Smallest fix:** Create missing balances with `INSERT IGNORE` or `INSERT … ON DUPLICATE KEY UPDATE id=id` (native `@Modifying` query), then `findForUpdate`. Alternatively, create them in a `REQUIRES_NEW` transaction.

#### P2-4 Lock ordering can deadlock multi-line operations
* **Type:** Potential risk.
* **Where:**
  * `OrderService.confirm` reserves in `aggregateItems` insertion order (`LinkedHashMap` by item `createdAt`).
  * `FulfillmentService.dispatch` consumes in package-content order.
* **Impact:** Two orders with lines (A, B) and (B, A) lock balances in opposite order. InnoDB aborts one of them, and `CannotAcquireLockException` surfaces as HTTP 500.
* **Smallest fix:** Sort the aggregates by `(skuId, warehouseId)` before locking. Map `PessimisticLockingFailureException` and `CannotAcquireLockException` to 409 "retry".

#### P2-5 Module boundaries are documented but bypassed
* **Type:** Verified, against `ARCHITECTURE.md:10` ("other modules call application services").
* **Where:**
  * `orderops` → `order.SalesOrderRepository`, `order.OrderItemRepository`, `fulfillment.FulfillmentRepository` (and mutates them, see P1-2).
  * `shipping` → `fulfillment.ShipmentRepository` and mutates `fulfillment.Shipment` booking fields.
  * `marketplace` → `inventory.InventoryBalanceRepository` (`MyntraOperationsService.resolveInventoryItems`, l.276) and `channel.ChannelConnectionRepository`.
  * `marketplace` → `shipping.CredentialCipher` and `shipping.storage.LabelStorage` (cross-cutting infrastructure that lives inside a business module).
* **Impact:** Invariants can be bypassed, as P1-2 shows. Ownership of the `shipments` table is ambiguous.
* **Smallest fix:**
  1. Route writes through the owning service (`OrderService`, `FulfillmentService`).
  2. Expose a read method on `InventoryService` for available quantity.
  3. Move `CredentialCipher` and `LabelStorage` to a shared infrastructure package (for example `…/one/crypto` and `…/one/storage`).
  4. Add one ArchUnit test that forbids `..repository` access across top-level packages. It is cheap and prevents regressions.

#### P2-6 Authorization is coarse and lives only in controllers
* **Type:** Verified (design gap).
* **Where:** `@PreAuthorize("hasRole('OWNER')")` appears only on credential, channel and courier-config endpoints. Only 5 of 42 `MyntraController` mappings are guarded.
* **Impact:** `MEMBER` users can:
  * adjust and issue stock;
  * change warehouse status;
  * create and delete SKU or warehouse channel mappings, which decide marketplace order routing;
  * cancel orders in bulk;
  * accept or reject Myntra orders and push inventory;
  * run simulator actions.

  Services have no role checks, so any new controller inherits no protection.
* **Smallest fix:** Decide the permission matrix. Apply `@PreAuthorize` at least to inventory adjust/issue, warehouse status, channel mapping CRUD, bulk cancel and Myntra write operations.

#### P2-7 Session and authentication hardening
* **Type:** Mixed (verified gaps and potential risks).
* `…/one/identity/RefreshCookies.java:16` hardcodes `secure(false)` (verified).
* `IdentityService.refresh` (l.89):
  * does not check user or tenant status;
  * has no detection of reused rotated tokens (no token family);
  * is racy under concurrent refresh.

  `AccountStatus` has only `ACTIVE`, and there is no API to deactivate users. There is no way to offboard a member; refresh tokens rotate indefinitely.
* No throttling or lockout on `/api/auth/login` or `/register` (potential risk).
* **Smallest fix:**
  * Make `secure` configurable and default it to `true`.
  * Check `status == ACTIVE` for user and tenant in `refresh`.
  * Revoke all of a user's tokens when a revoked token is presented again.
  * Add a basic per-IP or per-email attempt limiter.

#### P2-8 Credential encryption design limits rotation
* **Type:** Potential risk.
* **Where:** `…/one/shipping/CredentialCipher.java`.
* **Detail:**
  * The key is `SHA-256(passphrase)`, with no KDF and no key-material length check.
  * The ciphertext has no key-id or version prefix, so the key cannot be rotated without downtime.
  * There is no AAD binding to `(tenantId, rowId)`, so ciphertexts can be swapped between rows by anyone with DB write access.
* **Smallest fix:**
  * Require a 32-byte base64 key.
  * Prefix ciphertext with `v1:`.
  * Pass `tenantId:connectionId` as GCM AAD.
  * Support decryption with a previous key during rotation.

#### P2-9 Query efficiency: N+1 lookups on every list endpoint, plus a missing index
* **Type:** Verified.
* **Where:**
  * `OrderService.list` → `toSummary` (l.601) queries items per order. `OrderOpsHooksImpl.enrichSummaries` (l.58) queries items again, plus a warehouse lookup and fulfillments, per order. A page of 100 issues roughly 400 queries.
  * `FulfillmentService.list` (l.59) → `toSummary` calls `orders.get()` per row. That builds the full order detail: channel, items and reservations.
  * `InventoryService.listBalances` and `listMovements` look up SKU and warehouse once per distinct id.
  * `OrderService.toDetail` (l.661) calls `listActiveReservationsForReference` on every order view. `inventory_reservations` has no index on `reference_id`, only `(tenant_id, status)` and `(tenant_id, active_ref)`, so every call scans the tenant's active reservations.
  * The `warehouseId` filter in `FulfillmentService.list` is applied after paging, so pages come back short and `totalElements` is wrong.
* **Smallest fix:**
  1. Add index `(tenant_id, reference_id, status)` on `inventory_reservations`.
  2. Add batch repository methods (`findByOrderIdIn`, `findByIdIn`) and build maps in the list methods.
  3. Move the warehouse filter into the JPQL query.

#### P2-10 No application logging or correlation
* **Type:** Verified (zero `Logger` usages in `…/one/`).
* **Detail:**
  * `OrderService.bulkAction` turns unexpected exceptions into "Unexpected error" without logging them.
  * Integration failures are recorded only in DB rows, which roll back in the cases described in P2-1.
* **Smallest fix:** Add SLF4J logging at integration and error boundaries: provider calls, sync `complete`, and the exception handler for 5xx. Add an MDC filter for request id, tenant id and user id.

#### P2-11 Single-instance assumptions
* **Type:** Potential risk (on horizontal scale-out).
* **Detail:**
  * `MyntraTokenManager` uses JVM `synchronized` locks for single-flight token renewal.
  * `MyntraRateLimiter` keeps windows in memory, so the effective limit is N × configured.
  * `LocalFileLabelStorage` writes to a local filesystem.
* **Smallest fix:** Before scaling out, use a DB row lock (`SELECT … FOR UPDATE` on `channel_connections`) for token renewal and shared object storage. Until then, document "single replica" as a deployment constraint.

#### P2-12 The exception mapping hides real causes
* **Type:** Verified.
* **Where:** `…/one/web/ApiExceptionHandler.java#handleConflict` (l.42).
* **Detail:**
  * Every `DataIntegrityViolationException` becomes "A record with those details already exists". That includes CHECK failures such as `reserved_quantity <= on_hand_quantity` and FK violations.
  * Optimistic or pessimistic lock failures and `UnexpectedRollbackException` become HTTP 500.
* **Smallest fix:** Distinguish duplicate-key from CHECK/FK violations using the SQL state or constraint name. Map locking exceptions to 409.

### P3

#### P3-1 Every new entity insert runs `merge` (an extra SELECT), and some `try/catch` blocks around `save` are dead code
* **Type:** Verified.
* **Detail:**
  * IDs are application-assigned UUIDs, and no entity implements `Persistable`.
  * `InventoryBalance.version` is a primitive, so Spring Data's `isNew` falls back to an `id == null` check.
  * Every `save(new …)` therefore does a SELECT followed by an INSERT. Because nothing is flushed, the `catch (DataIntegrityViolationException)` blocks in `OrderService.createInternal` and `FulfillmentService.dispatch` never fire.
* **Fix:** Add a small `@MappedSuperclass` implementing `Persistable<UUID>` with a transient `isNew` flag, or use `saveAndFlush` where the catch matters.

#### P3-2 DRY: copy-pasted helpers and number generators
* **Type:** Verified / subjective.
* **Detail:**
  * Private helpers are duplicated: `requirePage` (6 files), `blankToNull` (7), `requireText` (5), `normalize*` (6), SHA-256 digest (6).
  * `ORD-`, `FF-`, `SHP-`, `RET-` and batch numbers use `System.currentTimeMillis()` plus `Math.random()`, duplicated in 4 services. A collision surfaces as a misleading 409. `FulfillmentService.createPackage` contains `substring(0, Math.min(40, 20))`.
* **Fix:** Add one `web/Requests` utility and one `ReferenceNumbers` component.

#### P3-3 The tag-loop "processing lock" does not exclude concurrent requests
* **Type:** Verified, but has a safety net.
* **Where:** `TagLoopWorkflowService#acquireLock` (l.651).
* **Detail:** The lock is written in the same transaction as the work, so concurrent requests cannot see it. `releaseLock`'s `findById` returns the same first-level-cache instance. Duplicate tag values are still blocked by `uk_myntra_tag_assigned_value`.
* **Fix:** Use `PESSIMISTIC_WRITE` on the job read, or a conditional `UPDATE … WHERE processing_lock_token IS NULL OR processing_locked_at < ?`.

#### P3-4 `picklistHtml` likely drops its activity event
* **Type:** Likely defect.
* **Where:** `FulfillmentBatchService#picklistHtml` (l.265) is `@Transactional(readOnly = true)` and self-invokes `picklist()` (l.222), which writes `PICKLIST_GENERATED`.
* **Detail:** The write runs under read-only flush mode, so it is not persisted, or it fails on a read-only connection.
* **Related:** `picklist` sums *ordered* quantities, including already-fulfilled orders, instead of outstanding pick quantities.

#### P3-5 Exceptions swallowed inside transactional methods
* **Type:** Potential risk.
* **Detail:** `OrderService.toSummary` and `OrderOpsHooksImpl.enrichSummaries` catch `RuntimeException` from `warehouses.get(...)`, a transactional proxy. If that exception ever occurs, the participating transaction is already marked rollback-only, and the request fails with `UnexpectedRollbackException`.

#### P3-6 Schema and migration hygiene
* **Type:** Verified / subjective.
* **Detail:**
  * `skus` has a redundant `idx_skus_tenant_code`, which duplicates `uk_skus_tenant_code` (`V3__products.sql`).
  * `idx_returns_warehouse_created` is misnamed: it is `(tenant_id, created_at)`.
  * Enum `CHECK` lists are redefined by drop-and-add in later migrations (V7, V8, V10, V11, V13), so each new enum value needs a migration.
  * MySQL DDL is not transactional. Multi-statement migrations such as V9 and V10 leave partial state if they fail midway.
* **Fix:** Keep one logical change per migration and accept the CHECK churn, or replace the CHECKs with lookup tables. That choice is subjective.

#### P3-7 FKs are not tenant-composite
* **Type:** Potential risk (defense in depth).
* **Detail:** Child FKs reference `(id)`, not `(tenant_id, id)`. Cross-tenant references are prevented only by service code, which is correct today. Composite FKs on the core chain (`order_items` → `orders`, `fulfillment_items` → `order_items`) would make that guarantee structural.

#### P3-8 Deactivation and archiving rules are inconsistent
* **Type:** Verified.
* **Detail:**
  * `WarehouseService.updateStatus` (l.147) deactivates warehouses that still have stock or reservations.
  * `InventoryService.restock` (through `applyOnHand`) requires an *active* SKU and warehouse. Returns of archived SKUs, or into inactive warehouses, therefore cannot be restocked.

#### P3-9 Smaller items
* **Type:** Subjective / minor.
* **Detail:**
  * `OrderService` (~800 lines) mixes lifecycle, bulk orchestration, preview and CSV export. Extracting `OrderBulkService` would clarify SRP.
  * `@Lazy OrderService self` and fully qualified names inline (`java.util.Optional`, `org.springframework…Autowired`) are style issues.
  * The CSV export does not escape leading `=`, `+`, `-` or `@`, so external ids from marketplaces could inject formulas.
  * `PasswordRules` limits by characters, but bcrypt truncates at 72 *bytes*.

---

## 4. Ten most important improvements before production

1. **Remove secret defaults and fail fast at startup** (P0-1). Move dev values to a `local` profile.
2. **Lock reservations in `releaseReservation` and `consumeReservation`.** Lock the balance, then re-read the reservation `FOR UPDATE` and re-check `ACTIVE`. Add a test that cancels the same order twice in parallel (P0-2).
3. **Add `@Version` to `orders`, `fulfillments`, `fulfillment_items`, `packages`, `returns`, `return_items`, `shipments` and `inventory_reservations`**, and map optimistic-lock failures to 409. This closes the confirm/cancel, double-restock and over-allocation races (P1-1).
4. **Restrict `assignWarehouse` to `NEW` and `ON_HOLD` orders, and route it through `OrderService`.** `orderops` must not write `order` repositories (P1-2, P2-5).
5. **Implement fulfillment cancellation and cascade it from order cancellation.** Block pick, pack and dispatch on cancelled orders (P1-3).
6. **Take provider and marketplace HTTP calls out of DB transactions.** Persist `PENDING`, success and failure in separate short transactions, as `MyntraOperationsService` already does (P2-1).
7. **Add a lease or TTL for `PROCESSING` sync operations,** and either implement retries or stop reporting `RETRY_SCHEDULED` (P1-4).
8. **Make inventory locking deterministic and recoverable.** Sort `(skuId, warehouseId)` before locking, replace the `lockOrCreateBalance` catch-and-retry with an idempotent insert, and map lock exceptions to 409 (P2-3, P2-4, P2-12).
9. **Harden authorization and sessions.** Apply role checks to stock, mapping, bulk-cancel and marketplace write operations. Make the refresh cookie `Secure`. Check status on refresh, detect reuse, and throttle login. Namespace manual reservations (P2-2, P2-6, P2-7).
10. **Operational readiness.** Add structured logging with request, tenant and user MDC. Add the `(tenant_id, reference_id, status)` index on `inventory_reservations`, and remove the N+1 lookups in the order, fulfillment and inventory list endpoints (P2-9, P2-10).

---

## 5. Limits of this audit

* Findings were verified by reading code and reasoning about Spring, Hibernate and InnoDB semantics. I did not run the test suite and did not write reproduction tests, because the brief excluded modifying the repository. P0-2 and P1-1 should be confirmed with a parallel integration test (Testcontainers is already set up).
* The existing tests contain one concurrency test (`InventoryFlowTest`): two *different* references on the same balance, which the balance lock protects. Same-reservation, same-order and same-return races are not covered.
* The frontend and the correctness of the Myntra PPMP API contract were out of scope.
