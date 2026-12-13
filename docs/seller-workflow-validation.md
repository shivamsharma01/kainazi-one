# Seller Workflow Validation (Assignment N)

> **Read this first.**
> - **Automated ≠ seller acceptance.** Everything below is automated test coverage against a disposable database. No seller has used, reviewed or signed off on this software, and none is claimed here.
> - **MOCK ≠ production Myntra.** The scenario uses the in-repo `MOCK` marketplace adapter and `MOCK` courier provider. Nothing here proves behaviour against production (or sandbox) Myntra, a real courier, or real labels. `kainazi.marketplace.mock.enabled` is `false` by default and `ProductionSafetyValidator` refuses to start the `prod` profile with it enabled.
> - The companion register of audit findings and their status is `docs/audit-closure-register.md`.

Baseline: HEAD after Assignment M (`b3d15d7`) plus **uncommitted Assignment N work in the working tree**: the new tests `SellerWorkflowValidationTest` and `PackageReferenceTest`; fixes to `FulfillmentService`, `OrderService`, `TagLoopWorkbookIO`, `TagLoopWorkflowService`, `MarketplaceSyncService`, and `MarketplaceSyncTx` (with related test additions). Nothing from Assignment N is committed yet.

**Suite results (2026-12-13):** `./mvnw -B test` → 232 tests, 0 failures, BUILD SUCCESS (includes this scenario). `./mvnw -B -DskipTests package` → BUILD SUCCESS. Frontend `npm test` → 53 files / 215 tests passed; `npm run build` → SUCCESS. Re-run `SellerWorkflowValidationTest` after the richer scenario rewrite if the working tree changes again.

---

## 1. Deterministic scenario

The test `SellerWorkflowValidationTest.sellerDayKeepsOrdersInventoryShipmentsAndReturnsConsistent` runs one scripted "seller day" against Testcontainers MySQL 8.4 through `MockMvc` (full Spring context, real Flyway migrations V1–V18, real security filter chain). A second method, `ownerOnlyOperationsRejectMemberWhileDailyOperationsStayOpenToMember`, covers the OWNER/MEMBER permission split. Names carry a random 8-character suffix so reruns do not collide.

### 1.1 Cast and setup

| Element | Value |
|---|---|
| Tenant 1 | "Seller Day {suffix}", registered via `/api/auth/register`; the registrant is **OWNER** |
| Tenant 2 | "Other Seller {suffix}" — cross-tenant isolation (404 / empty lists on scenario objects) |
| MEMBER | Created by OWNER via `/api/users`; day-to-day stock, pick, pack, book, and return receive/inspect |
| Warehouses | **2**: `North DC` (`N-…`) and `South DC` (`S-…`) |
| Catalog | **2 products / 3 SKUs**: Black Tee → `TEE-M-…`, `TEE-L-…`; Blue Jeans → `JEANS-32-…` |
| Channels | Healthy `MOCK` (`day-…`) plus failing `MOCK` (`fail-…` with `failInventory:true`) |
| Mappings | `EXT-TEE-M`, `EXT-JEANS-32`; warehouses `EXT-WH-N` → North, `EXT-WH-S` → South |
| Stock (MEMBER receives) | Tee-M: 20 North + 5 South; Tee-L: 15 North; Jeans-32: 12 South |

### 1.2 Steps and expectations (main test)

| Phase | Action | Expected result |
|---|---|---|
| **A Setup** | Authenticate healthy channel; create warehouses/SKUs/mappings; MEMBER receives opening stock | Balances match opening stock; channel `HEALTHY` |
| **B Intake** | Seed multi-line channel order Tee-M×3 North + Jeans×2 South; re-import; unmapped SKU seed | Order `NEW`, 0 reservations; re-import same id; unmapped → 422 and no extra CHANNEL order |
| **C Confirm / hold** | Confirm imported + two manual multi-warehouse orders; second confirm 409; oversized confirm 409 with no reservation; hold on confirmed 409; hold→reopen→confirm→cancel on a NEW order | Reservations match balances; cancel releases; integrity SQL clean |
| **D Fulfill** | Create fulfillment on imported order; full-pick Tee-M; **short-pick** Jeans 1 of 2; over-pack rejected; **3 packages** dispatched; second fulfillment 409 (F-04); cancel remainder to release short-pick stock; fully fulfill the other two orders | Short task `SHORT`; order becomes `PARTIALLY_FULFILLED` then `CANCELLED`; other orders `FULFILLED`; integrity clean |
| **E Shipping** | Book with `failBook` courier → 502 + OPEN `FULFILLMENT_FAILED`; rebook healthy courier; resolve exception; label; track to `DELIVERED` | `bookingStatus` FAILED then BOOKED; exception RESOLVED |
| **F Sync** | Inventory + fulfillment push on healthy channel; inventory push on failing channel | SUCCEEDED vs 502 with sync `RETRY_SCHEDULED` and OPEN `MARKETPLACE_SYNC_FAILED` |
| **G Returns** | RTO on delivered shipment 409; customer return (restock + DAMAGED) via South hub; RTO on in-transit shipment, duplicate RTO 409, partial restock, complete | Movements `CUSTOMER_RETURN` / `RTO_RESTOCK`; balances updated; integrity clean |
| **Isolation** | Tenant 2 reads Tenant 1 order/shipment/channel/stock | 404 or empty |

### 1.3 Gaps and intentional omissions

- **Tag Loop** workbook lifecycle is **not** in this scenario; see `TagLoopLifecycleIntegrityFlowTest`, `TagLoopFlowTest`, `TagLoopWorkbookIOTest` (F-10).
- **F-03** second fulfillment for *outstanding* quantity is covered by `FulfillmentFlowTest.allowsSecondFulfillmentForOutstandingQuantityAfterPartialWave`, not this scenario (this scenario asserts a short-picked remainder cannot start a new fulfillment — F-04).
- **F-02** blank package reference is covered only by `PackageReferenceTest` (packages here use explicit refs).
- **F-06** order totals are not asserted here; see `OrderServiceTest` / `OrderMoneyTest`.

---

## 2. Expected results (summary)

| Topic | Expected outcome |
|---|---|
| Tenant isolation | Tenant 2 cannot read Tenant 1 resources (404 / empty) |
| Idempotent intake | Re-import returns the same order id; unmapped SKU creates no order |
| Confirm / reserve | Multi-order confirm reserves correctly; double confirm and oversize confirm are 409 |
| Hold | Hold after confirm rejected; hold → reopen → confirm → cancel releases stock |
| Short pick (F-04) | Remainder cannot be re-fulfilled; cancel releases remaining ACTIVE reservations |
| Multi-package | Three packages / shipments on one fulfillment; over-pack quantity rejected |
| Shipping failure | Failed book persists FAILED + exception; rebook + resolve succeeds |
| Sync failure | Healthy push SUCCEEDED; failing push leaves `RETRY_SCHEDULED` + OPEN exception |
| Returns / RTO | Delivered RTO rejected; customer return restock+damaged; in-transit RTO + duplicate 409 |
| Integrity | Read-only SQL: no negative/over-reserved balances; reserved = ACTIVE sum; on-hand/reserved match movement ledger (checkpoints throughout) |
| Permissions | Second test: MEMBER 403 on channel/marketplace credentials/courier/user create; MEMBER still can stock/orders/push |

---

## 3. Mapping: Part 3 sections A–G to tests

Labels A–G follow the Assignment N brief. Existing module tests listed below were included in the 2026-12-13 full backend suite re-run (232 tests, BUILD SUCCESS).

| Label | Part 3 section | `SellerWorkflowValidationTest` coverage | Existing module tests that go deeper |
|---|---|---|---|
| **A** | Setup | Phase A + MEMBER stock receive; second test OWNER-only create | `IdentityFlowTest`, `ProductFlowTest`, `WarehouseFlowTest`, `ChannelFlowTest`, `InventoryFlowTest` |
| **B** | Intake / confirm / hold | Phases B–C (import idempotency, unmapped 422, confirm/hold/cancel) | `MarketplaceFlowTest`, `OrderLifecycleConcurrencyFlowTest`, `OrderMoneyTest`, `OrderServiceTest` (F-06) |
| **C** | Picking | Phase D short-pick + full picks | `FulfillmentFlowTest` (incl. F-03 second wave), `FulfillmentLifecycleConcurrencyFlowTest`, `OrderOpsFlowTest` |
| **D** | Pack / Tag Loop | Phase D three packages. **Tag Loops not in scenario** | `PackageReferenceTest` (F-02); `TagLoopLifecycleIntegrityFlowTest`, `TagLoopFlowTest`, `TagLoopWorkbookIOTest` (F-10) |
| **E** | RTD / shipping | Phase E booking failure/recovery, label, delivered | `ShippingReliabilityTest`, `ShippingFlowTest`, `MyntraMarketplaceFlowTest` (local test server only) |
| **F** | Returns / RTO | Phase G customer return + RTO happy path + delivered RTO reject | `ReturnIntegrityTest`, `ReturnFlowTest` |
| **G** | Exceptions | Phases E–F exception open/resolve + sync failure | `MarketplaceReliabilityTest`, `OrderOpsFlowTest`, `ErrorContractFlowTest` |

Gaps: Tag Loops and real Myntra paths are not in the seller-day script; frontend is Vitest/JSDOM only (section 6).

---

## 4. Role and permission matrix

Roles are `OWNER` (the registrant) and `MEMBER` (created by the OWNER). Enforcement today is `@PreAuthorize("hasRole('OWNER')")` on selected controller methods; anything without an annotation is open to any authenticated user of the tenant.

| Capability | OWNER | MEMBER | Enforced by | Automated evidence |
|---|---|---|---|---|
| Create users | Yes | **No** | `UserController` | `ownerOnlyOperationsRejectMember…` (403) |
| Create / change channel connections and status | Yes | **No** | `ChannelController` | Same second test + `ChannelFlowTest` |
| Marketplace credentials / authenticate | Yes | **No** | `MarketplaceController` | Same second test + `MarketplaceFlowTest` |
| Courier configurations | Yes | **No** | `CourierConfigController` | Same second test + `ShippingFlowTest` |
| Hold, fulfill, pick, pack, dispatch, book, label | Yes | Yes | no annotation | Main scenario uses MEMBER for warehouse work and booking |
| Receive / inspect returns | Yes | Yes | no annotation | Main scenario MEMBER receive/inspect |
| Confirm / cancel / return approve-complete | Yes | **Not restricted in code** | no annotation | Main scenario uses both roles for confirm; MEMBER can cancel/RTO in places |
| Inventory write-off, warehouse deactivate, bulk cancel | Yes | **Yes — not restricted** | no annotation | Flagged as **F-56 / P2-6** product decision |

**Decision pending (F-56 / P2-6):** MEMBER can perform destructive operations today. This table is current behaviour, not recommended policy.

---

## 5. Integrity reconciliation checks

What `SellerWorkflowValidationTest.assertInventoryIntegrity` asserts (via `JdbcTemplate`, at multiple checkpoints):

| Check | Asserted? |
|---|---|
| No negative on-hand / reserved; reserved ≤ on-hand | **Yes**, repeatedly |
| Per-balance `reserved_quantity` equals `SUM(ACTIVE inventory_reservations)` | **Yes**, repeatedly |
| On-hand and reserved reconcile to the movement ledger | **Yes**, repeatedly |
| Short-picked remainder cannot start a new fulfillment (409); cancel releases remaining reservations | **Yes** (phase D) |
| Cross-tenant isolation on orders/shipments/channels/stock | **Yes** |
| Order total vs line sums (F-06) | **No** — covered by unit tests |

There is **no automatic repair** of already-inconsistent production data (engineering audit P0-2).

---

## 6. Usability review notes (Astra / UX audit)

Source: `docs/kainazi-one-ux-audit.md` and `docs/audit-closure-register.md` (A-01..A-35). **Not seller feedback.** Vitest JSDOM only; no browser / keyboard / SR / scanner / seller walkthrough.

### 6.1 Addressed in part (J / K / L)

A-01..A-04, A-09, A-19 → `FIXED_NOT_FULLY_VERIFIED`. A-22 contrast tokens → `FIXED_AND_VERIFIED` by WCAG calculation only (no CI contrast test). Partial: A-05, A-06, A-11, A-14, A-16..A-18, A-20, A-21, A-24, A-25.

### 6.2 Still OPEN

A-07 (picklist/Myntra docs; also F-39), A-08 (UUID/first-100 SKU), A-10 (Myntra environment), A-12 (button hierarchy), A-13 (SLA urgency), A-15 (order detail layout), A-23 (field-level validation).

### 6.3 What is not known

Whether J/K/L changes reduce real warehouse mistakes; scanner/tablet behaviour; whether Home work-queue counts match sellers' "today's work". No moderated walkthrough has happened.

---

## 7. Defects discovered and fixed during Assignment N

All fixes are **uncommitted**. None are seller-accepted or production-Myntra proven.

| Finding | Defect | Fix | Test | Honest status |
|---|---|---|---|---|
| **F-02** | Blank package reference crashed (`substring(0, 20)` on ~16 chars) | `truncatePackageReference` | `PackageReferenceTest` | FIXED_AND_VERIFIED (unit); no blank-ref HTTP test |
| **F-03** | Second fulfillment always 409 via `markProcessing` | Call `markProcessing` only when CONFIRMED | `FulfillmentFlowTest.allowsSecondFulfillment…` | FIXED_AND_VERIFIED; short-pick remainder still blocked (F-04) |
| **F-06** | Order total ignored line discount/tax | Σ line totals into `orderTotal` | `OrderServiceTest`, `OrderMoneyTest` | FIXED_AND_VERIFIED (unit) |
| **F-10** | Numeric Pack Log IDs → scientific notation | `TagLoopWorkbookIO.cellString` via BigDecimal plain ints | `TagLoopWorkbookIOTest` | FIXED_NOT_FULLY_VERIFIED (Excel ~15-digit limit) |
| *(N)* | Tag Loop generate 500 "Missing sync attempt row" (REPEATABLE READ vs REQUIRES_NEW) | `MarketplaceSyncTx.requireAttemptVisible` | `TagLoopFlowTest`, `TagLoopLifecycleIntegrityFlowTest` | Covered by Tag Loop flows |
| *(N)* | Regenerate after reassign 409 (idempotency keyed only on job id) | Idempotency includes `job.updatedAt` | Same Tag Loop flows | Allows regenerate; F-13 still clears stale workbook |

Not fixed in this scenario:

- **F-04** (`PRODUCT_DECISION_REQUIRED`): short-pick remainder stays reserved until order cancel; scenario asserts the 409 on a second fulfillment and cancel-to-release path.
- **P1-3** (`PARTIALLY_FIXED`): no single-fulfillment cancel API.

---

## 8. Findings that bound what this scenario can claim

- **Unresolved P0:** none.
- **Unresolved P1-band:** F-04 (`PRODUCT_DECISION_REQUIRED`); Opus P1-3 (`PARTIALLY_FIXED`).
- **Fable P1s:** none OPEN. F-02/F-03/F-06 `FIXED_AND_VERIFIED`; F-10 `FIXED_NOT_FULLY_VERIFIED`.
- **Product decisions:** F-22, F-56/P2-6, F-04 (and confirm F-03 second-wave intent).

---

## 9. Commands to run the tests

Backend integration tests use Testcontainers (Docker required for MySQL 8.4).

```bash
cd backend
./mvnw -Dtest=SellerWorkflowValidationTest test
./mvnw -Dtest='PackageReferenceTest,OrderMoneyTest,TagLoopWorkbookIOTest' test
./mvnw test
```

```bash
cd frontend
npm test
npm run build
```

A green run proves the automated assertions on that machine. It does not prove seller acceptance, production Myntra behaviour, or closure of every open finding in `docs/audit-closure-register.md`.
