# Kainazi One — Manual Test Data

> Synthetic dataset for Assignment AH manual execution. **No real PII, seller credentials, or production secrets.**  
> Companion: [manual-test-plan.md](manual-test-plan.md) · [manual-test-execution-template.md](manual-test-execution-template.md)

**Application revision under test:** `ad973a0` (no application code commits after AC; docs through AF `84a48a8`).  
**Schema:** Flyway **V21**.

---

## 1. Conventions

| Rule | Value |
|---|---|
| Email domain | `@example.test` only |
| Password (all synthetic users) | `TestPass1!` (meets 8–72 byte rule; local only) |
| Tenant A prefix | `MT-A-` |
| Tenant B prefix | `MT-B-` |
| IDs in this doc | Logical names; record real UUIDs in the execution log during AH |
| Reuse | Items marked **reusable** may be shared across cases; **recreate** after destructive cases |
| Cleanup | Prefer deactivating/archiving; full reset = wipe DB / fresh Compose volume (see plan §A) |

Never paste production Myntra keys into this file. For MYNTRA connection tests use only **local Mockify / approved sandbox** credentials stored via the UI (OWNER), not committed here.

---

## 2. Tenants and users

| ID | Entity | Purpose | Initial state | Relationships | Reuse | Cleanup |
|---|---|---|---|---|---|---|
| **T-A** | Tenant “Manual Test Alpha” | Primary ops tenant | Created via register | OWNER-A, MEMBER-A | Recreate on full reset | Deactivate tenant only if isolating; else wipe DB |
| **OWNER-A** | `owner.alpha@example.test` | Admin for T-A | ACTIVE OWNER | T-A | Reusable | — |
| **MEMBER-A** | `member.alpha@example.test` | Daily ops T-A | ACTIVE MEMBER | Invited by OWNER-A | Reusable | Deactivate if needed |
| **T-B** | Tenant “Manual Test Beta” | Isolation peer | Separate register | OWNER-B, MEMBER-B | Recreate on full reset | — |
| **OWNER-B** | `owner.beta@example.test` | Admin for T-B | ACTIVE OWNER | T-B | Reusable | — |
| **MEMBER-B** | `member.beta@example.test` | Daily ops T-B | ACTIVE MEMBER | Invited by OWNER-B | Reusable | — |
| **USER-INACTIVE-A** | Optional second MEMBER | Inactive login negative | Create then deactivate | T-A | Recreate | Already inactive |

**Registration values (T-A):** company `Manual Test Alpha`, displayName `Owner Alpha`, email/password as above.  
**Registration values (T-B):** company `Manual Test Beta`, displayName `Owner Beta`.

---

## 3. Warehouses (Tenant A)

| ID | Code | Name | Status | Purpose | Reuse |
|---|---|---|---|---|---|
| **WH-A1** | `WH-ALPHA-1` | Alpha Main | ACTIVE | Primary stock & fulfillment | Reusable |
| **WH-A2** | `WH-ALPHA-2` | Alpha Overflow | ACTIVE | Multi-warehouse / second wave | Reusable |
| **WH-A-INACTIVE** | `WH-ALPHA-X` | Alpha Closed | Create ACTIVE then deactivate when clear | Inactive restriction tests | Recreate after use |

**Tenant B:** **WH-B1** `WH-BETA-1` ACTIVE — isolation only (do not share IDs across tenants).

**Deactivate rule:** WH-A-INACTIVE must have OH=0 and R=0 and no open fulfillment before deactivate (per product rules).

---

## 4. Products and SKUs (Tenant A)

| ID | Product code/name | SKU code | Status | Purpose |
|---|---|---|---|---|
| **P-TEE** | `PRD-TEE` / Tee Shirt | — | ACTIVE | Parent |
| **SKU-TEE-S** | — | `SKU-TEE-S` | ACTIVE | Main sellable; sufficient stock scenarios |
| **SKU-TEE-M** | — | `SKU-TEE-M` | ACTIVE | Second line / multi-SKU order |
| **SKU-TEE-ARCH** | — | `SKU-TEE-ARCH` | Create ACTIVE then archive | Archived SKU restriction |
| **P-HAT** | `PRD-HAT` / Cap | — | ACTIVE | Secondary product |
| **SKU-HAT-1** | — | `SKU-HAT-1` | ACTIVE | Low / zero stock scenarios |

**Tenant B:** **SKU-B-1** under product `PRD-BETA` — isolation only.

---

## 5. Channel connections (Tenant A)

| ID | Type | Name / external hint | Status | Purpose | Credentials |
|---|---|---|---|---|---|
| **CH-MOCK-A** | `MOCK` | `mock-alpha-main` | ACTIVE | Order ingest, sync happy path | NONE / empty as allowed |
| **CH-MOCK-FAIL** | `MOCK` | `mock-alpha-fail` | ACTIVE | Inventory push failure → exception | Configure fail flag if UI/API supports (`failInventory` style) — else skip cases marked N/A |
| **CH-MYNTRA-TEST** | `MYNTRA` | `myntra-alpha-test` | PENDING→ACTIVE | Mockify-only ops | OWNER enters **test-only** creds in UI; never commit |
| **CH-B-MOCK** | `MOCK` | on T-B | ACTIVE | Cross-tenant negative | — |

**SKU mappings (T-A):**

| Mapping ID | SKU | Connection | External SKU | Status |
|---|---|---|---|---|
| **MAP-TEE-MOCK** | SKU-TEE-S | CH-MOCK-A | `EXT-TEE-S` | ACTIVE |
| **MAP-HAT-MOCK** | SKU-HAT-1 | CH-MOCK-A | `EXT-HAT-1` | ACTIVE |

**Warehouse mappings:**

| Mapping ID | Warehouse | Connection | External WH | Status |
|---|---|---|---|---|
| **MAP-WH-MOCK** | WH-A1 | CH-MOCK-A | `EXT-WH-1` | ACTIVE |

---

## 6. Inventory balances (Tenant A) — target opening state

Receive into WH-A1 / WH-A2 **before** order scenarios. Record actual OH/R/A in the execution log.

| Balance ID | SKU | Warehouse | Target OH | Target R | Target A | Purpose |
|---|---|---|---:|---:|---:|---|
| **BAL-TEE-S-A1** | SKU-TEE-S | WH-A1 | **100** | 0 | 100 | Sufficient stock |
| **BAL-TEE-M-A1** | SKU-TEE-M | WH-A1 | **40** | 0 | 40 | Multi-SKU |
| **BAL-TEE-S-A2** | SKU-TEE-S | WH-A2 | **20** | 0 | 20 | Multi-WH |
| **BAL-HAT-A1** | SKU-HAT-1 | WH-A1 | **5** | 0 | 5 | Insufficient / partial |
| **BAL-HAT-ZERO** | SKU-HAT-1 | WH-A2 | **0** | 0 | 0 | Zero stock (create balance via receive 1 then issue 1, or leave absent) |

**Movement notes:** First receive on empty balance → expect `OPENING_STOCK`; later → `STOCK_IN`.

---

## 7. Courier configurations (Tenant A, OWNER)

| ID | Provider | Name | Status | Purpose |
|---|---|---|---|---|
| **CR-MANUAL** | `MANUAL` | `manual-alpha` | ACTIVE | Manual book / label / tracking |
| **CR-MOCK** | `MOCK` | `mock-courier-alpha` | ACTIVE | Mock book / sync tracking |
| **CR-MOCK-FAIL** | `MOCK` | Optional fail-book creds | ACTIVE | Booking failure persistence — only if test harness supports |

---

## 8. Order / fulfillment scenario seeds (logical)

Create these **during** the named test cases (not all upfront). Names are for cross-reference.

| ID | How created | Intended use | Stock impact |
|---|---|---|---|
| **ORD-MAN-01** | Manual, 10× SKU-TEE-S @ WH-A1 | Happy confirm→dispatch | Needs A≥10 |
| **ORD-MAN-02** | Manual, 3× SKU-HAT-1 @ WH-A1 | Insufficient confirm (A=5, order 6+) | Use after BAL-HAT set |
| **ORD-MAN-HOLD** | Manual 2× SKU-TEE-S | Hold / reopen / confirm-from-hold | Small |
| **ORD-MAN-CANCEL** | Manual 4× SKU-TEE-S | Cancel before FF | Release R |
| **ORD-MAN-PARTIAL** | Manual 10× SKU-TEE-S | Short-pick + second wave | Partial consume |
| **ORD-MAN-MULTI** | Manual lines on WH-A1 + WH-A2 | Multi-warehouse | Split |
| **ORD-MOCK-01** | MOCK import via CH-MOCK-A | Channel NEW→confirm | Mapping required |
| **ORD-RET-01** | Fulfilled then customer return | RESTOCK / DAMAGED | After dispatch |
| **ORD-RTO-01** | Dispatched shipment not DELIVERED | RTO | After book/ship |

Fulfillments / packages / shipments inherit IDs from UI; log as **FF-***, **PKG-***, **SHP-*** in the execution sheet.

---

## 9. Batches and exceptions

| ID | Purpose | Notes |
|---|---|---|
| **BAT-A1** | Batch for WH-A1 with ≥1 CONFIRMED/PROCESSING order | Complete/picklist cases |
| **BAT-EMPTY** | OPEN batch no orders | Complete rejection |
| **BAT-WRONG-WH** | Attempt add order with lines not matching batch WH | 409 expected |
| **EXC-OPEN-01** | Open exception (create or from failed sync) | Resolve with note in UI |

---

## 10. Tag Loop fixtures

| ID | Description | Source |
|---|---|---|
| **TL-JOB-01** | Job on CH-MYNTRA-TEST | Created in UI |
| **TL-SRC** | Small valid Pack Log–style xlsx | Build minimal file for AH; keep under **5 MB** |
| **TL-TPL** | Official/template-shaped xlsx | Same; or upload once and reuse template id |
| **TL-BAD** | Corrupt / wrong-sheet file | Negative upload |
| **TL-OVERSIZE** | File **> 5 MB** | Expect 413 |
| **TL-RE-BAD** | Generated workbook with broken assignment values | Re-upload validation failure |
| **TL-RE-OK** | Corrected re-upload matching generation | Success → complete |

Exact column layouts must match what Tag Loop IO expects (see Tag Loop tests / myntra doc). If a fixture cannot be built, mark related cases **BLOCKED** with reason — do not invent production portal files.

**Portal upload:** out of scope for Kainazi One automation; note only as manual boundary.

---

## 11. Isolation probe data (Tenant B)

| ID | Purpose |
|---|---|
| **ORD-B-01** | Any order/SKU UUID visible only to T-B |
| Cross-tenant attempts | MEMBER-A / OWNER-A must not read T-B ids via URL or API |

---

## 12. Dataset build order (recommended)

1. Register T-A + OWNER-A; invite MEMBER-A.  
2. Register T-B + OWNER-B; invite MEMBER-B.  
3. Create WH-A1, WH-A2, WH-B1.  
4. Create products/SKUs; archive SKU-TEE-ARCH when needed.  
5. Create CH-MOCK-A (+ mappings); optional CH-MYNTRA-TEST.  
6. Receive BAL-* targets.  
7. Create CR-MANUAL, CR-MOCK (OWNER).  
8. Proceed with plan modules D→L; create ORD-* as each case requires.

---

## 13. Full reset

```bash
# Destructive — only on local disposable DB
docker compose down -v
docker compose up -d
# Restart backend so Flyway V1–V21 applies to empty schema
# Clear KAINAZI_SHIPPING_STORAGE directory if testing labels/Tag Loop files
```

Do **not** reset mid-run unless the execution log records a fresh baseline.
