# Kainazi One — Manual Test Plan

> Executable plan for Assignment **AH**. Preparation only in AG — **do not execute here**.  
> Product context: [product-guide.md](product-guide.md) · Status rules: [status-and-scenario-handbook.md](status-and-scenario-handbook.md)  
> Data: [manual-test-data.md](manual-test-data.md) · Log sheet: [manual-test-execution-template.md](manual-test-execution-template.md)

**Application revision:** `ad973a0` (AC stability evidence). Docs through AF `84a48a8`. No backend/frontend behavior commits after `ad973a0` as of AG.  
**Auth:** [authorization-matrix.md](authorization-matrix.md) · **Ops:** [operations.md](operations.md) · **Gate:** [stability-gate-decision.md](stability-gate-decision.md)

---

## 0. How to use

1. Build dataset per [manual-test-data.md](manual-test-data.md) §12.  
2. Run cases in the **execution sequence** (§14).  
3. Log each result in the execution template.  
4. Prefer **fresh DB** for P0 security/isolation and first lifecycle pass; later P2/P3 may reuse T-A.  
5. Mark concurrency proofs as **automation-backed**; manual notes are observational only.

### Case field legend

Each case below includes: **ID · Module · Priority · Type · Preconditions · Data · Steps · Expected · Inventory · Related · Evidence · Cleanup · Automation**.

---

## A. Environment and startup

### ENV-P0-01 — Compose MySQL up
| | |
|---|---|
| **Priority / Type** | P0 / Positive |
| **Preconditions** | Docker available; `.env` from `.env.example` (local placeholders only) |
| **Data** | — |
| **Steps** | 1. `docker compose up -d` 2. Wait healthy 3. Confirm port 3306 |
| **Expected** | MySQL 8.4 container running; DB `kainazi` exists |
| **Inventory** | none |
| **Related** | none |
| **Evidence** | `docker compose ps` |
| **Cleanup** | leave up for suite |
| **Automation** | AC fresh-DB notes |

### ENV-P0-02 — Backend start + Flyway V21 + health
| | |
|---|---|
| **Priority / Type** | P0 / Positive |
| **Preconditions** | JDK 21; ENV-P0-01; `SPRING_PROFILES_ACTIVE=local` |
| **Steps** | 1. `cd backend && ./mvnw spring-boot:run` (or packaged jar) 2. GET `/actuator/health/liveness` 3. GET `/actuator/health/readiness` |
| **Expected** | Process up on `:8081`; both probes UP; logs show Flyway to version **21** |
| **Inventory / Related** | none |
| **Evidence** | health JSON; Flyway log line |
| **Cleanup** | keep running |
| **Automation** | AC packaged startup; `FlywayMigrationFlowTest` |

### ENV-P0-03 — Frontend serve
| | |
|---|---|
| **Priority / Type** | P0 / Positive |
| **Preconditions** | Node 22+; backend up |
| **Steps** | 1. `cd frontend && npm ci && npx ng serve` 2. Open `http://localhost:4200` |
| **Expected** | Login/register reachable; API proxied (use **localhost** not 127.0.0.1 to avoid CORS issues) |
| **Evidence** | browser load |
| **Cleanup** | keep running |
| **Automation** | none (manual) |

### ENV-P1-01 — Safe reset between major runs
| | |
|---|---|
| **Priority / Type** | P1 / Recovery |
| **Steps** | 1. Stop API 2. `docker compose down -v && docker compose up -d` 3. Clear `KAINAZI_SHIPPING_STORAGE` 4. Restart API 5. Re-register tenants |
| **Expected** | Empty schema re-migrates V1–V21; no leftover labels/workbooks |
| **Cleanup** | document new baseline in run log |
| **Automation** | AC fresh container pattern |

**Browsers / viewports:** Chromium or Firefox latest; **1440**, **768**, **390** for L-module cases. Human inspection required.

---

## B. Authentication and tenant isolation

### AUTH-P0-01 — OWNER register + login
| | |
|---|---|
| **Module** | Auth | **P0** | Positive |
| **Preconditions** | Fresh or unused email |
| **Data** | OWNER-A / T-A |
| **Steps** | 1. `/register` fill company, displayName, email, password 2. Submit 3. Land home 4. Sign out 5. Login |
| **Expected** | Account created; JWT session; home shows tenant name; re-login succeeds |
| **Inventory** | none |
| **Related** | tenant + user ACTIVE OWNER |
| **Evidence** | screenshot home; `/api/me` |
| **Cleanup** | keep OWNER-A |
| **Automation** | account lifecycle / seller-day register |

### AUTH-P0-02 — Invalid login
| | |
|---|---|
| **P0** | Negative |
| **Data** | OWNER-A wrong password |
| **Steps** | 1. Login with bad password |
| **Expected** | Error shown; no home access; no valid session cookie/token usable for `/api/me` |
| **Inventory** | none |
| **Cleanup** | — |
| **Automation** | login tests |

### AUTH-P0-03 — Logout + refresh restore
| | |
|---|---|
| **P0** | Positive / Security |
| **Data** | OWNER-A |
| **Steps** | 1. Login 2. Logout → `/login` 3. Login again 4. Refresh browser on `/orders` |
| **Expected** | After logout APIs unauthorized; after login refresh restores session via refresh cookie |
| **Evidence** | network 401 then 200 |
| **Automation** | `RefreshCookiesTest` |

### AUTH-P0-04 — MEMBER invite + login
| | |
|---|---|
| **P0** | Positive |
| **Data** | OWNER-A creates MEMBER-A |
| **Steps** | 1. Home as OWNER → add member 2. Logout 3. Login as MEMBER-A |
| **Expected** | MEMBER can open orders/inventory; cannot add members (message) |
| **Related** | user MEMBER ACTIVE |
| **Automation** | `RoleAuthorizationFlowTest` / seller-day OWNER-only |

### AUTH-P0-05 — OWNER-only channel create blocked for MEMBER
| | |
|---|---|
| **P0** | Security |
| **Data** | MEMBER-A |
| **Steps** | 1. Open `/channels/new` as MEMBER 2. Attempt create if UI allows |
| **Expected** | Redirect and/or API 403; no new channel |
| **Automation** | `RoleAuthorizationFlowTest` |

### AUTH-P0-06 — Cross-tenant isolation
| | |
|---|---|
| **P0** | Security |
| **Preconditions** | T-A and T-B seeded; ORD-B-01 or SKU-B-1 id known |
| **Data** | OWNER-A vs T-B ids |
| **Steps** | 1. As OWNER-A open `/orders/{ORD-B-01}` 2. Call APIs with T-B UUIDs if needed |
| **Expected** | 404/403; no T-B payload; lists never show T-B rows |
| **Inventory** | none |
| **Automation** | `TenantIsolationSecurityFlowTest` |

### AUTH-P1-01 — Inactive member cannot login
| | |
|---|---|
| **P1** | Negative |
| **Data** | USER-INACTIVE-A |
| **Steps** | 1. OWNER deactivates member 2. Login as that email |
| **Expected** | Login rejected; deactivated user cannot use refresh |
| **Automation** | `AccountLifecycleFlowTest` |

### AUTH-P1-02 — Courier config OWNER-only
| | |
|---|---|
| **P1** | Security |
| **Data** | MEMBER-A |
| **Steps** | 1. Visit `/shipping/couriers` |
| **Expected** | Redirect to `/shipping`; no create access |
| **Automation** | role tests |

---

## C. Catalog and warehouse

### CAT-P1-01 — Create product + SKUs
| | |
|---|---|
| **P1** | Positive |
| **Data** | P-TEE, SKU-TEE-S, SKU-TEE-M |
| **Steps** | 1. `/products/new` 2. Add SKUs on detail |
| **Expected** | Product/SKUs ACTIVE; searchable on list |
| **Inventory** | none until receive |
| **Cleanup** | reusable |
| **Automation** | product flow tests |

### CAT-P1-02 — Duplicate SKU code rejected
| | |
|---|---|
| **P1** | Negative |
| **Data** | second SKU with `SKU-TEE-S` |
| **Steps** | 1. Create duplicate code |
| **Expected** | 409/validation error; only one SKU row |
| **Inventory** | none |

### CAT-P1-03 — Archive SKU blocks new stock ops
| | |
|---|---|
| **P1** | Boundary |
| **Data** | SKU-TEE-ARCH |
| **Steps** | 1. Archive SKU 2. Attempt receive |
| **Expected** | Receive rejected; archived SKU not offered for new orders (or rejected on submit) |
| **Automation** | inventory/product rules |

### CAT-P1-04 — Warehouse create + deactivate when clear
| | |
|---|---|
| **P1** | Positive / Negative |
| **Data** | WH-A1; WH-A-INACTIVE |
| **Steps** | 1. Create WH-A1 2. Create WH-A-INACTIVE 3. With OH/R=0 deactivate 4. With stock present attempt deactivate on WH-A1 |
| **Expected** | Clear WH deactivates; stocked WH returns 409 and stays ACTIVE |
| **Inventory** | unchanged on failed deactivate |
| **Automation** | warehouse deactivate / P3-8 |

### CAT-P1-05 — Channel SKU + WH mappings
| | |
|---|---|
| **P1** | Positive |
| **Data** | MAP-TEE-MOCK, MAP-WH-MOCK |
| **Steps** | 1. On SKU detail add mapping to CH-MOCK-A 2. On WH detail add mapping |
| **Expected** | Mappings ACTIVE; listed on detail |
| **Related** | enables MOCK import |

---

## D. Inventory

### INV-P0-01 — Opening receive arithmetic
| | |
|---|---|
| **P0** | Positive |
| **Data** | BAL-TEE-S-A1: receive **100** |
| **Preconditions** | SKU-TEE-S, WH-A1 ACTIVE |
| **Steps** | 1. Note empty/absent balance 2. `/inventory/receive` qty 100 3. Open balances + movements |
| **Expected** | OH=100 R=0 A=100; movement `OPENING_STOCK` (or STOCK_IN if balance existed) |
| **Inventory** | before 0/0/0 → after 100/0/100 |
| **Evidence** | balance UI + movement type |
| **Automation** | `InventoryFlowTest` |

### INV-P0-02 — Confirm reserves; available drops
| | |
|---|---|
| **P0** | Positive |
| **Data** | ORD-MAN-01 qty 10 on BAL-TEE-S-A1 |
| **Preconditions** | INV-P0-01 done (100/0/100) |
| **Steps** | 1. Create manual order 10× SKU-TEE-S WH-A1 2. Confirm |
| **Expected** | Order CONFIRMED; OH=100 R=10 A=90; movement `RESERVATION` |
| **Related** | ACTIVE reservation ref=orderId |
| **Automation** | order confirm + inventory |

### INV-P0-03 — Dispatch consumes OH and R
| | |
|---|---|
| **P0** | Positive |
| **Preconditions** | ORD-MAN-01 confirmed; fulfillment pick/pack complete for 10 |
| **Steps** | 1. Dispatch package |
| **Expected** | OH=90 R=0 A=90; `ORDER_DEDUCTION`; order progresses toward FULFILLED |
| **Automation** | fulfillment dispatch / consume tests |

### INV-P1-01 — Issue and adjust
| | |
|---|---|
| **P1** | Positive |
| **Data** | BAL-TEE-M-A1 |
| **Steps** | 1. Receive 40 2. Issue 5 3. Adjust +2 IN |
| **Expected** | After issue OH=35; after adjust OH=37; movements STOCK_OUT / ADJUSTMENT_IN; R unchanged 0 |
| **Automation** | inventory service tests |

### INV-P1-02 — Insufficient confirm
| | |
|---|---|
| **P1** | Negative |
| **Data** | BAL-HAT-A1 OH=5; order qty **6** |
| **Steps** | 1. Create order 6× SKU-HAT-1 2. Confirm |
| **Expected** | 409 insufficient; order remains NEW; OH=5 R=0 A=5 |
| **Automation** | order confirm stock checks |

### INV-P1-03 — Short-pick release
| | |
|---|---|
| **P1** | Positive |
| **Data** | ORD-MAN-PARTIAL: confirm 10 on TEE-S (assume 100/0/100 → 100/10/90) |
| **Steps** | 1. Create FF 2. Pick 6 3. Complete pick |
| **Expected** | Task SHORT; OH=100 R=6 A=94; `RESERVATION_RELEASE` 4; line clamped |
| **Related** | handbook numeric example |
| **Automation** | `FulfillmentFlowTest` / seller-day short-pick |

### INV-P1-04 — Manual release of order reservation blocked
| | |
|---|---|
| **P1** | Negative / Regression |
| **Preconditions** | Confirmed order with ACTIVE reservation |
| **Steps** | 1. `/inventory/reservations` release using order UUID as reference |
| **Expected** | **409**; R unchanged; must cancel order instead |
| **Automation** | `InventoryConcurrencyFlowTest` (P2-2 release half) |

### INV-P2-01 — P2-2 reserve-under-order-UUID (controlled)
| | |
|---|---|
| **P2** | Negative / Documented limitation |
| **Preconditions** | Create order ORD-P22 in NEW; do **not** confirm yet; note order UUID |
| **Data** | Dedicated order; BAL with A≥1 |
| **Steps** | 1. Manual reserve 1 unit with reference = that order UUID 2. Attempt confirm order |
| **Expected** | Reserve succeeds (gap); confirm **409 already reserved**; order not CONFIRMED. **This is a known limitation (P2-2), not a new P0 bug** unless behavior differs |
| **Inventory** | After step1: R+=1; after failed confirm: unchanged |
| **Cleanup** | Cancel/release via supported paths or DB reset; do not leave stranded orders in shared dataset |
| **Automation** | documented in audit; concurrency suite covers release side |

### INV-P1-05 — Write-off idempotent
| | |
|---|---|
| **P1** | Recovery |
| **Steps** | 1. Write-off qty 1 with reference `WO-MT-1` 2. Repeat same type+ref |
| **Expected** | First OH−1; second no double decrement (idempotent) |
| **Automation** | `InventoryIntegrityTest` |

### INV-P1-06 — Movement history filters
| | |
|---|---|
| **P1** | Positive |
| **Steps** | 1. Open `/inventory/movements` 2. Filter by SKU/WH |
| **Expected** | Prior movements listed; empty vs error distinguished |
| **Automation** | FE inventory specs |

---

## E. Orders

### ORD-P1-01 — Manual create
| | |
|---|---|
| **P1** | Positive |
| **Data** | ORD-MAN-01 |
| **Steps** | 1. `/orders/new` lines 2. Submit |
| **Expected** | Status NEW; detail shows lines/warehouse; timeline/history entry |
| **Inventory** | none |

### ORD-P1-02 — Hold, reopen, confirm-from-hold
| | |
|---|---|
| **P1** | Positive |
| **Data** | ORD-MAN-HOLD |
| **Steps** | 1. Hold → ON_HOLD 2. Reopen → NEW 3. Hold again 4. Confirm from ON_HOLD |
| **Expected** | Hold/reopen no inventory change; confirm-from-hold → CONFIRMED + reserve (allowed product rule) |
| **Inventory** | reserve only on confirm |
| **Automation** | `OrderStatusTransitionsTest`, OrderFlowTest |

### ORD-P1-03 — Cancel before fulfillment
| | |
|---|---|
| **P1** | Positive |
| **Data** | ORD-MAN-CANCEL confirmed |
| **Steps** | 1. Cancel with reason |
| **Expected** | CANCELLED; ACTIVE reservations released; R back |
| **Automation** | order cancel flows |

### ORD-P1-04 — Cancel after partial dispatch rejected
| | |
|---|---|
| **P1** | Negative |
| **Preconditions** | Order with FF that has dispatched qty > 0 |
| **Steps** | 1. Cancel order |
| **Expected** | **409**; order not CANCELLED; consumed stock remains deducted |
| **Automation** | fulfillment cancel / order cancel hooks |

### ORD-P1-05 — MOCK ingest then confirm
| | |
|---|---|
| **P1** | Positive |
| **Data** | CH-MOCK-A, mappings, ORD-MOCK-01 |
| **Steps** | 1. Import/seed MOCK order 2. Confirm when stock OK |
| **Expected** | CHANNEL order NEW without reserve; after confirm reserved |
| **Automation** | `MarketplaceFlowTest`, seller-day |

### ORD-P2-01 — Filters, pagination, bulk preview
| | |
|---|---|
| **P2** | Positive / Usability |
| **Steps** | 1. Apply status filter 2. Page if >page size 3. Select orders 4. Preview Confirm 5. Execute only if preview valid 6. Fail preview path: force bad selection if possible |
| **Expected** | Chips show applied filters; preview failure clears/blocks execute; no silent bulk |
| **Automation** | `order-list.spec.ts` |

### ORD-P2-02 — Activity timeline idempotency (observation)
| | |
|---|---|
| **P2** | Regression |
| **Steps** | 1. Confirm order 2. Refresh detail repeatedly |
| **Expected** | No duplicate confirm events for same logical action; timeline ordered |
| **Automation** | `OrderTimelineIntegrityFlowTest` (primary proof) |

---

## F. Fulfillment

### FF-P1-01 — Full pick pack dispatch
| | |
|---|---|
| **P1** | Positive |
| **Preconditions** | Confirmed order with stock |
| **Steps** | 1. Create FF 2. Pick full qty 3. Complete 4. Package 5. Pack 6. Dispatch |
| **Expected** | Statuses CREATED→…→DISPATCHED; shipment created NOT_BOOKED; inventory consumed; order FULFILLED if all qty |
| **Automation** | `FulfillmentFlowTest` |

### FF-P1-02 — Zero-pick then residual wave
| | |
|---|---|
| **P1** | Boundary |
| **Steps** | 1. Complete pick with 0 2. Verify SHORT + release 3. Create second FF for remaining 4. Complete normally |
| **Expected** | First wave cancelled or left short-clamped; second fulfills remainder |
| **Automation** | short-pick / V19 |

### FF-P1-03 — Cancel FF before dispatch
| | |
|---|---|
| **P1** | Positive |
| **Steps** | 1. Create FF 2. Cancel FF |
| **Expected** | FF CANCELLED; undispicked reservation released; order not cancelled |
| **Automation** | `FulfillmentCancelFlowTest` |

### FF-P1-04 — Cancel FF after dispatch rejected
| | |
|---|---|
| **P1** | Negative |
| **Steps** | 1. Dispatch at least one package 2. Cancel FF |
| **Expected** | 409; FF remains |
| **Automation** | cancel flow tests |

### FF-P2-01 — Persist pick qty before complete (UI)
| | |
|---|---|
| **P2** | Usability / Regression (A-01) |
| **Steps** | 1. Enter pick qty ≠ default 2. Complete without separate save if UI combines |
| **Expected** | Completed qty matches entered; button shows quantity |
| **Automation** | `fulfillment-detail.spec.ts` |

---

## G. Shipping

### SHIP-P1-01 — MANUAL book + label + manual tracking
| | |
|---|---|
| **P1** | Positive |
| **Data** | CR-MANUAL; dispatched shipment |
| **Steps** | 1. Book manual with AWB 2. Generate label 3. Download 4. Generate again (same bookingVersion) 5. Add tracking IN_TRANSIT then DELIVERED |
| **Expected** | Booking BOOKED; label PDF; second generate reuses version; logistics advances monotonically to DELIVERED |
| **Inventory** | none |
| **Automation** | `ShippingFlowTest` |

### SHIP-P1-02 — MOCK book + sync tracking
| | |
|---|---|
| **P1** | Positive |
| **Data** | CR-MOCK |
| **Steps** | 1. `book` (not manual) 2. Sync tracking |
| **Expected** | BOOKED; sync adds events; MANUAL sync-on-MOCK-path N/A |
| **Note** | MOCK ≠ live courier proof |

### SHIP-P1-03 — Booking failure persisted + rebook
| | |
|---|---|
| **P1** | Recovery |
| **Preconditions** | Fail-book config if available; else BLOCKED |
| **Steps** | 1. Book failing 2. Observe FAILED 3. Fix/rebook |
| **Expected** | FAILED stored; rebook from FAILED allowed; version++ on success |
| **Automation** | `ShippingReliabilityTest` |

### SHIP-P1-04 — Out-of-order tracking ignored for derived status
| | |
|---|---|
| **P1** | Boundary |
| **Preconditions** | Logistics DELIVERED |
| **Steps** | 1. Add lower-rank event (e.g. IN_TRANSIT) |
| **Expected** | Derived status stays DELIVERED; no regression |
| **Automation** | shipping reliability / rank tests |

### SHIP-P1-05 — cancelBooking after DELIVERED rejected
| | |
|---|---|
| **P1** | Negative |
| **Steps** | 1. On DELIVERED shipment cancel booking |
| **Expected** | 409/rejected |
| **Automation** | shipping guards |

---

## H. Returns and RTO

### RET-P1-01 — Customer return RESTOCK
| | |
|---|---|
| **P1** | Positive |
| **Data** | ORD-RET-01 fulfilled |
| **Steps** | 1. Create return eligible qty 2. Approve → transit → receive → inspect RESTOCK → complete |
| **Expected** | COMPLETED; OH↑ by accepted restock qty; movement CUSTOMER_RETURN; duplicate receive 409 |
| **Automation** | `ReturnFlowTest`, `ReturnIntegrityTest` |

### RET-P1-02 — DAMAGED / QUARANTINE no restock
| | |
|---|---|
| **P1** | Positive |
| **Steps** | Inspect DAMAGED or QUARANTINE → complete |
| **Expected** | OH unchanged for those units; complete allowed when qty accounted |
| **Inventory** | no CUSTOMER_RETURN increase |

### RET-P1-03 — Incomplete inspection blocks complete
| | |
|---|---|
| **P1** | Negative |
| **Steps** | Receive then complete without inspecting all items |
| **Expected** | 409; status not COMPLETED |

### RET-P1-04 — RTO happy path
| | |
|---|---|
| **P1** | Positive |
| **Data** | ORD-RTO-01 shipment not DELIVERED/CANCELLED |
| **Steps** | 1. Create RTO 2. Receive/inspect RESTOCK 3. Complete |
| **Expected** | Starts IN_TRANSIT; RTO_RESTOCK on restock |
| **Automation** | seller-day RTO |

### RET-P0-01 — Second RTO rejected
| | |
|---|---|
| **P0** | Negative |
| **Steps** | 1. Create second RTO same shipment |
| **Expected** | 409 |
| **Automation** | return integrity unique |

### RET-P1-05 — RTO on DELIVERED rejected
| | |
|---|---|
| **P1** | Negative |
| **Steps** | Create RTO after DELIVERED |
| **Expected** | Rejected |

---

## I. Order operations

### OPS-P1-01 — Home work queues
| | |
|---|---|
| **P1** | Positive |
| **Steps** | 1. `/home` 2. Click open exceptions queue link |
| **Expected** | Counts load; links navigate with query; failure shows retry (not stale success) |
| **Automation** | `home.spec.ts` |

### OPS-P1-02 — Batch lifecycle + picklist
| | |
|---|---|
| **P1** | Positive |
| **Data** | BAT-A1 + confirmed orders WH-A1 |
| **Steps** | 1. Create batch 2. Add orders 3. Start 4. Open/print picklist 5. Complete after picks done |
| **Expected** | Picklist qty = outstanding; complete succeeds only when outstanding pick 0 |
| **Automation** | `BatchPicklistCompletionFlowTest`, `OrderOpsFlowTest` |

### OPS-P1-03 — Complete with outstanding pick rejected
| | |
|---|---|
| **P1** | Negative |
| **Steps** | Complete PROCESSING batch while outstanding pick > 0 |
| **Expected** | 409 |

### OPS-P1-04 — Wrong warehouse membership
| | |
|---|---|
| **P1** | Negative |
| **Steps** | Add order whose lines ≠ batch warehouse |
| **Expected** | 409 |

### OPS-P2-01 — Exception resolve requires UI note
| | |
|---|---|
| **P2** | Usability / Regression |
| **Data** | EXC-OPEN-01 |
| **Steps** | 1. Resolve with empty note 2. Resolve with note |
| **Expected** | Empty blocked in UI; with note → RESOLVED; refresh failure keeps success warning if simulated |
| **Automation** | exception-list behavior (AB); API note optional |

### OPS-P2-02 — Exception dedupe by source
| | |
|---|---|
| **P2** | Recovery |
| **Steps** | Trigger same failure source twice if possible |
| **Expected** | Single OPEN exception for same sourceReference |
| **Automation** | marketplace reliability / ensureOpenForSource |

### OPS-P2-03 — Bulk preview then action
| | |
|---|---|
| **P2** | Positive |
| **Steps** | Preview HOLD on selection → execute |
| **Expected** | Only eligible orders change; preview lists outcomes |
| **Automation** | order-list bulk specs |

---

## J. Marketplace and Myntra

### MKT-P1-01 — MOCK connection + import
| | |
|---|---|
| **P1** | Positive |
| **Data** | CH-MOCK-A |
| **Steps** | 1. Ensure ACTIVE MOCK 2. Import/seed order 3. List sync ops |
| **Expected** | Order CHANNEL NEW; sync SUCCEEDED or visible attempt |
| **Note** | Not production Myntra |
| **Automation** | `MarketplaceFlowTest` |

### MKT-P2-01 — Sync failure + explicit retry
| | |
|---|---|
| **P2** | Recovery |
| **Data** | CH-MOCK-FAIL if available |
| **Steps** | 1. Push inventory failing 2. Observe FAILED / FAILED_RETRYABLE 3. Explicit retry |
| **Expected** | Failure persisted; retry is explicit (no assumption of auto-scheduler) |
| **Automation** | `MarketplaceReliabilityTest` |
| **If unavailable** | NOT_APPLICABLE |

### MKT-P1-02 — Inbound capture / IGNORED / replay rules
| | |
|---|---|
| **P1** | Security / Regression |
| **Steps** | 1. POST callback without key → reject 2. With key + unknown body → IGNORED 3. Attempt replay IGNORED |
| **Expected** | Auth required; IGNORED no order mutation; replay refused |
| **Automation** | `MyntraCallbackInboundFlowTest` |
| **Note** | Use local connection callback key only |

### MKT-P2-02 — Accept/reject internal linkage (Mockify/test only)
| | |
|---|---|
| **P2** | Positive |
| **Preconditions** | CH-MYNTRA-TEST with **test** creds; linked order |
| **Steps** | 1. Accept → expect confirm/hold release per handbook 2. Separate order Reject → cancel if allowed |
| **Expected** | Internal status matches handbook §10.4 |
| **If no test env** | BLOCKED / NOT_APPLICABLE |

### MKT-P2-03 — RTD / cancelItems linkage check
| | |
|---|---|
| **P2** | Boundary / Documented limitation |
| **Steps** | 1. Invoke RTD (test env) 2. Observe internal order status |
| **Expected** | External call may succeed; **internal order may stay CONFIRMED** (unlinked by design). Record actual. Do **not** treat as production proof |
| **Automation** | `MyntraMarketplaceFlowTest` |

### MKT-P3-01 — Credentials OWNER-only
| | |
|---|---|
| **P3** | Security |
| **Steps** | MEMBER opens Myntra credentials |
| **Expected** | Cannot save; OWNER can |
| **Automation** | role matrix |

---

## K. Tag Loop

### TL-P2-01 — Happy path generate → validate → complete
| | |
|---|---|
| **P2** | Positive |
| **Data** | TL-JOB-01, TL-SRC, TL-TPL |
| **Steps** | 1. Create job 2. Upload source 3. Template 4. Assign 5. Generate 6. Download 7. Re-upload OK 8. Complete |
| **Expected** | Status chain to COMPLETED; download works; **portal upload not performed by app** |
| **Automation** | `TagLoopFlowTest` |
| **If fixtures missing** | BLOCKED |

### TL-P2-02 — Re-upload validation failure then correct
| | |
|---|---|
| **P2** | Recovery |
| **Data** | TL-RE-BAD then TL-RE-OK |
| **Steps** | 1. Re-upload bad → stays GENERATED 2. Complete blocked 3. Upload good → REUPLOAD_VALIDATED 4. Complete |
| **Expected** | As handbook §9 |
| **Automation** | Tag Loop assign/validation tests |

### TL-P2-03 — Oversize upload
| | |
|---|---|
| **P2** | Boundary |
| **Data** | TL-OVERSIZE >5MB |
| **Steps** | Upload |
| **Expected** | 413 / error; job not advanced incorrectly |
| **Automation** | multipart config / FE 413 spec |

### TL-P3-01 — Invalid workbook
| | |
|---|---|
| **P3** | Negative |
| **Data** | TL-BAD |
| **Steps** | Upload corrupt file |
| **Expected** | Clear error; no silent COMPLETED |

---

## L. Frontend usability and accessibility

**All L cases require human/browser inspection** (Vitest ≠ browser).

### UI-P2-01 — Loading / empty / filtered-empty / error
| | |
|---|---|
| **P2** | Usability |
| **Steps** | On products/warehouses/batches/marketplace: load; empty catalog; filter no match; force error (stop API) + Retry |
| **Expected** | Distinct messages; no stale rows after failed filter; Retry recovers |
| **Automation** | AB list specs (JSDOM) |

### UI-P2-02 — Mutation success + refresh failure
| | |
|---|---|
| **P2** | Usability / Regression (A-25) |
| **Steps** | On order detail, succeed confirm then impair history refresh if possible (DevTools block) |
| **Expected** | Success retained; refreshWarning; not shown as failed mutation |
| **Automation** | `order-detail.spec.ts` |

### UI-P2-03 — Field validation order/stock
| | |
|---|---|
| **P2** | Usability |
| **Steps** | Submit invalid order/stock forms |
| **Expected** | Field errors + aria-invalid; focus first invalid |
| **Automation** | validation specs |

### UI-P3-01 — Responsive tables 1440 / 768 / 390
| | |
|---|---|
| **P3** | Usability |
| **Steps** | Orders, inventory, shipping, returns at three widths |
| **Expected** | Priority columns usable; no critical overflow blocking decisions (note gaps A-20) |
| **Evidence** | screenshots |

### UI-P3-02 — Keyboard + drawer focus
| | |
|---|---|
| **P3** | Usability |
| **Steps** | Tab through shell; open drawer; Escape; skip link |
| **Expected** | Focus visible; drawer trap/restore per accessibility.md |
| **Automation** | app-shell specs (not full SR) |

### UI-P3-03 — OWNER vs MEMBER nav differences
| | |
|---|---|
| **P3** | Usability |
| **Steps** | Compare home invite, channels edit, courier link, Myntra creds |
| **Expected** | Matches authorization matrix |

---

## 13. Stability-gate regression pack (explicit)

| Test ID | Historical theme | Manual focus | Automation backbone |
|---|---|---|---|
| AUTH-P0-06 | Tenant isolation / MOCK scoping | Cross-tenant URL/API | `TenantIsolationSecurityFlowTest` |
| INV-P0-02/03, INV-P1-03 | Reservation / consume / short-pick | Exact OH/R/A | Inventory + fulfillment suites |
| AUTH-P0-03 | Refresh/session | Logout/restore | `RefreshCookiesTest` |
| ORD-P1-03/04, FF-P1-03/04 | Confirm/cancel / FF cancel | 409 rules | Order/FF cancel tests |
| RET-P1-01, RET-P0-01 | Return/restock integrity | Dup receive / second RTO | `ReturnIntegrityTest` |
| TL-P2-01/02 | Tag Loop lifecycle / re-import | Status + complete gate | TagLoop*Test |
| SHIP-P1-03, MKT-P2-01 | Persisted failures | FAILED then retry | Shipping/Marketplace reliability |
| MKT-P1-02 | Inbound capture/dedupe/replay | IGNORED no mutation | Callback inbound tests |
| MKT-P2-03 | Packet/RTD idempotency & linkage | Record unlinked OMS | MyntraMarketplaceFlowTest |
| OPS-P1-02/03 | Picklist qty / batch complete | Outstanding pick 409 | BatchPicklistCompletionFlowTest |
| CAT-P1-03, CAT-P1-04 | Archived SKU / inactive WH | Reject ops | module tests |
| ORD-P2-02 | Timeline idempotency | No dup spam on refresh | `OrderTimelineIntegrityFlowTest` |
| UI-P2-02/03 | Validation + refreshWarning | Human confirm | FE specs |
| INV-P2-01 | P2-2 limitation | Controlled strand confirm | Documented gap |

**Concurrency:** Do not claim manual double-click proves race safety. Rely on `*ConcurrencyFlowTest`; optionally note UI double-submit behavior as observation only.

---

## 14. Recommended execution sequence

| Phase | Cases | DB |
|---|---|---|
| 0 | ENV-P0-01…03 | Fresh preferred |
| 1 | AUTH-P0-* , AUTH-P1-* | Fresh |
| 2 | CAT-* , INV-P0-01 | Build dataset |
| 3 | ORD-P1-01…05, INV-P0-02, FF-P1-*, INV-P0-03, INV-P1-03 | Same T-A |
| 4 | SHIP-P1-*, RET-*, OPS-* | Same |
| 5 | MKT-*, TL-* | Test creds only |
| 6 | INV-P2-01 isolated + cleanup | Dedicated order |
| 7 | UI-* viewports | Any |
| 8 | Regression pack spot-check any missed | — |

**Fresh DB required:** Phase 0–1 and any AUTH isolation redo.  
**Reusable dataset OK:** UI polish, read-only list checks, after core lifecycle green.

---

## 15. Known limitations (not fully locally provable)

| Area | Locally testable | Remains unverified |
|---|---|---|
| Myntra production | Mockify/test creds only | Partner approval, prod hosts, rate limits |
| Callbacks | Auth, capture, IGNORED | Verified business schemas / apply |
| Couriers | MANUAL/MOCK | Live booking/tracking |
| Multi-replica | Single instance only | HA throttle/storage |
| A11y | Keyboard/smoke | Full WCAG / SR audit |
| Seller acceptance | — | Real seller sign-off |

MOCK/Mockify **PASS ≠ production integration**.

---

## 16. Case count summary (planned)

| Module | Approx cases | P0 | P1 | P2 | P3 |
|---|---:|---:|---:|---:|---:|
| A Env | 4 | 3 | 1 | 0 | 0 |
| B Auth | 8 | 6 | 2 | 0 | 0 |
| C Catalog | 5 | 0 | 5 | 0 | 0 |
| D Inventory | 9 | 3 | 5 | 1 | 0 |
| E Orders | 7 | 0 | 5 | 2 | 0 |
| F Fulfillment | 5 | 0 | 4 | 1 | 0 |
| G Shipping | 5 | 0 | 5 | 0 | 0 |
| H Returns | 6 | 1 | 5 | 0 | 0 |
| I Ops | 7 | 0 | 4 | 3 | 0 |
| J Marketplace | 6 | 0 | 2 | 3 | 1 |
| K Tag Loop | 4 | 0 | 0 | 3 | 1 |
| L UI | 6 | 0 | 0 | 3 | 3 |
| **Total** | **~72** | **13** | **38** | **16** | **5** |

(Plus regression pack cross-links; some IDs serve dual purpose.)

---

## Document control

| Item | Value |
|---|---|
| Assignment | AG — Manual Testing Preparation |
| Execute in | Assignment AH |
| App code changed | **None** |
