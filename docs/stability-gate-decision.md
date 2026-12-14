# Stability Gate Decision (Assignment AD)

> Formal application-stability decision for **Kainazi One**. This is not seller acceptance, not production Myntra/courier approval, and not a full WCAG audit.

**Decision date:** 2026-12-14  
**Application revision evaluated:** `ad973a0` (`Harden frontend list reliability, forms, and order workspace UX.`)  
**Documentation / gate revision at decision time:** `ff07e3d` (AC evidence) + AD working-tree docs  
**AC evidence:** [docs/stability-verification.md](stability-verification.md)  
**Audit statuses (unchanged vocabulary):** [docs/audit-closure-register.md](audit-closure-register.md)

**Final decision:** `PASS_WITH_DOCUMENTED_LIMITATIONS`

---

## 1. Verified commit / revision

| Item | Value |
|---|---|
| Starting HEAD when AD began | `ff07e3d` — Record Assignment AC automated stability verification evidence |
| Application code under AC | `ad973a0` — AB frontend hardening |
| Prior hardening in history | `caca822` (Z), `642e866` (AA), `ad973a0` (AB), `ff07e3d` (AC) |
| Git status at AD start | Clean working tree on `main` at `ff07e3d` |
| Re-run of full ~32 min backend suite | **Not performed** — revision unchanged since AC; AC evidence consistent with repo |

AD assignment text incorrectly described V21 `idempotency_key` as nullable. The committed migration and AC clarification require **`NOT NULL`** after wiping `order_activity_events` (`V21__order_activity_idempotency.sql`). This gate uses the committed schema.

---

## 2. Summary of AC evidence (rechecked)

From `docs/stability-verification.md` against the repository:

| Claim | Recheck |
|---|---|
| Revision `ad973a0` | Matches AB commit; AC docs commit is `ff07e3d` |
| Backend **309** tests passed | Recorded in AC; not re-run (revision unchanged) |
| Frontend **234** tests passed | Recorded in AC |
| Production frontend build | Recorded SUCCESS |
| Fresh MySQL **8.4.11** Flyway **V1–V21** | Recorded; V21 file is wipe + `idempotency_key VARCHAR(160) NOT NULL` + unique `(tenant_id, idempotency_key)` |
| Packaged backend health | Recorded |
| Primary workflow / security suites | Recorded (seller-day MOCK, tenant isolation, etc.) |
| Browser smoke | Limited desktop + ~390px; **not** full a11y |
| Critical/high regressions | None reported by AC |

Backend/frontend versions in AC match `backend/pom.xml` (Spring Boot 4.2 / Java 21) and frontend Angular 22.x.

---

## 3. Security and tenant-isolation assessment

**Conclusion:** No unresolved critical security or tenant-isolation defect blocks application stability.

Supported by AC regression (`TenantIsolationSecurityFlowTest` and related suites) plus audit closure of critical auth/authorization items:

- Cross-tenant access: no OPEN critical findings; service-level tenant scoping remains the boundary.
- Authn/authz bypass: OWNER/MEMBER matrix documented; inactive accounts enforced; production refuses unsafe defaults / mock secrets.
- Credential exposure: Myntra secrets not returned on integration-status paths; OWNER credential visibility by design.
- Unauthenticated sensitive ops / unsafe label access: authenticated picklist/document paths per R/AC evidence.
- Marketplace outbound SSRF / callback auth: callbacks require `x-api-key`; unverified schemas stay investigation-only (`IGNORED`, not business mutations).
- Remaining auth gaps (in-memory login throttle, no per-IP, register unthrottled) are **operational / hardening limitations**, not open critical bypasses.

Lack of production partner credentials is an **external dependency**, not a security defect in the implemented boundaries.

---

## 4. Data-integrity assessment

**Conclusion:** Core inventory, order, fulfillment, return/RTO, and activity paths are protected for supported single-instance use. Remaining gaps are medium/low or intentional product constraints.

| Area | Assessment |
|---|---|
| On-hand / reserved quantities | Concurrent reservation and lifecycle covered in Z/AA suites |
| Reservation lifecycle | Confirm/cancel paths covered; generic **release** of order-linked reservations blocked (409) |
| Order confirm / cancel | Lifecycle + concurrency tests; failed cancel without false timeline event (F-48) |
| Fulfillment allocate / dispatch | Covered in flow tests; pick quantity persist-before-complete in FE specs |
| Returns / restock / RTO | Integrity tests; duplicate receive intended 409 (thin dedicated test → FNFV) |
| Duplicate / retry safety | Activity idempotency V21; marketplace sync/inbound dedupe; booking keys shipment-scoped |
| Tenant-scoped records | Isolation suite green under AC |
| Timeline consistency | F-48 FIXED_AND_VERIFIED |

**Notable non-blocking integrity gap:** P2-2 / F-24 — generic **reserve** under an existing order UUID can still strand confirm (“already reserved”). Release is guarded; reserve is not. Abuse or mistaken use by a tenant member can block confirm for that order; it is not cross-tenant corruption. Classified **NON_BLOCKING_GAP** for this gate (document + optional follow-up), not a critical integrity defect for normal supported workflows.

Concurrency remains subject to **single-instance / DB-lock** assumptions (P2-11).

---

## 5. Core workflow assessment

| Workflow | Implemented | Automated coverage | Known defects / limits | Safe within docs? |
|---|---|---|---|---|
| 1. Tenant / user setup | Yes | Account lifecycle / auth tests | Register unthrottled | Yes |
| 2. Catalog / SKU | Yes | Product flows + FE list specs | Create-form UX polish incomplete | Yes |
| 3. Warehouse setup | Yes | Warehouse flows + FE specs | Same | Yes |
| 4. Inventory ops | Yes | Integrity + concurrency | Manual receipt repeatable (F-52 product); reserve-under-order gap | Yes with care |
| 5. Order intake / management | Yes | Order lifecycle + FE | ON_HOLD→CONFIRMED (F-22 product); bulk UX partial | Yes |
| 6. Fulfillment / picking | Yes | Fulfillment flows + FE | SKU-first labels incomplete (A-21) | Yes |
| 7. Shipping MANUAL/MOCK | Yes | Shipping flows | No live courier | Yes (MOCK/MANUAL only) |
| 8. Marketplace MOCK / verified adapter | Yes | Marketplace / Myntra Mockify tests | Callbacks not applied; RTD/cancelItems unlinked; no production | Yes within Mockify/MOCK docs |
| 9. Returns / RTO | Yes | Return integrity / flows | Thin duplicate-receive test | Yes |
| 10. Batches / exceptions / Tag Loop | Yes | Batch/ops/Tag Loop suites + FE | EXCLUDED/FAILED unused; portal upload manual; Excel edge cases | Yes within docs |

Production Myntra and live courier success are **not** claimed.

---

## 6. Failure and recovery assessment

**Conclusion:** Important failures are generally observable, persisted where designed, and recoverable without silent success for core paths reviewed under AC/AB.

- API errors and marketplace sync/inbound rows record failure / ignored / retry states.
- Frontend AB patterns keep mutation success when post-mutation refresh fails (`refreshWarning`).
- Stale list-on-filter-failure cleared for key queues (A-05/A-06).
- Callbacks with unsupported schemas do **not** mutate orders (safe fail-closed for unverified payloads).
- Exceptions queue is partial (F-35): not every failure type raises an exception — **NON_BLOCKING_GAP**, not silent success of money/stock mutations.
- No evidence of critical “success” for failed inventory confirm under AC suites.

Stuck-indefinitely risk is mainly **external** (waiting for production callback application) or **operator** (order stranded by P2-2 reserve misuse).

---

## 7. Frontend consistency assessment

**Conclusion:** AB + AC evidence support usable consistency for supported screens; browser/a11y remain limited.

- Loading / empty / error distinctions improved (A-24).
- Mutation vs refresh failure separated (A-25).
- Field-level validation for order/stock create (A-23).
- Hierarchy on order detail (A-15).
- A-20 / A-21: preserve incomplete browser/accessibility evidence — **NON_BLOCKING_GAP**.
- Limited AC smoke at desktop and ~390px only.

---

## 8. Operational readiness assessment

**Conclusion:** Application is stable for **documented single-instance** operation. Production infrastructure and multi-replica HA are separate from this gate.

| Assumption | Gate treatment |
|---|---|
| Single-instance deploy | Documented (P2-11); required for throttle/rate/token JVM state + local labels |
| Local label / Tag Loop storage | Documented volume requirement |
| In-memory login throttling | Documented; multi-node weakens throttle |
| Backup / restore | Documented in operations |
| Secrets / prod fail-closed | Prod profile refuses MOCK secrets / unsafe JWT |
| Health probes | Liveness/readiness present |
| Deploy / rollback / Flyway | Ops docs; **note:** `operations.md` still said V18 in places — corrected under AD to V21 to match migrations and AC |
| Schema strategy | Flyway-only; ddl-auto validate |

Application stability ≠ “ready for multi-AZ HA production without redesign.”

---

## 9. Remaining audit findings and stability classifications

Audit **status** vocabulary is unchanged. Stability **classification** is separate.

### Counts (finding table rows, Assignment AD parse)

| Status | Opus | Fable | Astra | Total |
|---|---:|---:|---:|---:|
| FIXED_AND_VERIFIED | 23 | 42 | 7 | **72** |
| FIXED_NOT_FULLY_VERIFIED | 0 | 9 | 14 | **23** |
| PARTIALLY_FIXED | 2 | 6 | 14 | **22** |
| PRODUCT_DECISION_REQUIRED | 0 | 1 | 0 | **1** |
| DEFERRED | 5 | 0 | 0 | **5** |
| OPEN | 0 | 0 | 0 | **0** |

Distinct excl. A-26..A-35 mapping rows: **113** (FAV 72, FNFV 21, PARTIAL 14, DEFERRED 5, PRODUCT 1).

Stale executive-summary “OPEN” IDs (P3-2, F-48, A-15, A-23) are already `FIXED_AND_VERIFIED` in the finding tables; summary reconciled under AD.

### Classification table (non-FAV rows)

| Audit ID | Audit status | Stability classification | Reason | Next action |
|---|---|---|---|---|
| P2-2 | PARTIALLY_FIXED | NON_BLOCKING_GAP | Release guarded; reserve-under-order-id still possible | Optional AE: guard `reserve` like release |
| P2-7 | PARTIALLY_FIXED | NON_BLOCKING_GAP | Auth lifecycle fixed; throttle in-memory / per-email | Accept for single-instance; redesign for HA |
| P2-11 | DEFERRED | DEFERRED / EXTERNAL_DEPENDENCY | Single-replica + local files documented | Owner accept topology before multi-node |
| P3-6 | DEFERRED | DEFERRED | Schema hygiene only | Optional cleanup migration later |
| P3-7 | DEFERRED | DEFERRED | No composite tenant FKs; service scoping remains | None for stability |
| P3-9a | DEFERRED | DEFERRED | Large `OrderService` style | Refactor when touching module |
| P3-9b | DEFERRED | DEFERRED | `@Lazy` / FQN style | None |
| F-10 | FIXED_NOT_FULLY_VERIFIED | NON_BLOCKING_GAP | Numeric Pack Log fix + unit test; Excel precision edges remain | Seller Tag Loop walkthrough |
| F-16 | FIXED_NOT_FULLY_VERIFIED | NON_BLOCKING_GAP | 5 MB config + 413; no 1–5 MB backend upload test | Optional test |
| F-19 | FIXED_NOT_FULLY_VERIFIED | NON_BLOCKING_GAP | Throttle + prod Secure cookie; limits as P2-7 | Same as P2-7 |
| F-21 | PARTIALLY_FIXED | EXTERNAL_DEPENDENCY | Auth/dedupe/safe ignore; no verified schema → no business apply | Partner schema + AE apply design |
| F-22 | PRODUCT_DECISION_REQUIRED | PRODUCT_DECISION | ON_HOLD→CONFIRMED intentional in ARCHITECTURE | Owner confirm before changing transitions |
| F-24 | FIXED_NOT_FULLY_VERIFIED | NON_BLOCKING_GAP | Same as P2-2 release half | Same optional reserve guard |
| F-32 | FIXED_NOT_FULLY_VERIFIED | NON_BLOCKING_GAP | Sync failure row asserted; import→exception/health thin | Optional assertion expansion |
| F-34 | PARTIALLY_FIXED | EXTERNAL_DEPENDENCY | ORDER_UPDATED → IGNORED by design without schema | Same as F-21 |
| F-35 | PARTIALLY_FIXED | NON_BLOCKING_GAP | Some failure paths raise exceptions; not all | Expand exception coverage later |
| F-36 | PARTIALLY_FIXED | EXTERNAL_DEPENDENCY + PRODUCT_DECISION | Accept/reject linked; RTD/cancelItems unlinked pending mapping evidence | Owner + production mapping |
| F-39 | FIXED_NOT_FULLY_VERIFIED | NON_BLOCKING_GAP | Auth HTML picklist verified; print UI / packing station not | Pilot print walkthrough |
| F-42 | FIXED_NOT_FULLY_VERIFIED | NON_BLOCKING_GAP | Duplicate receive rejected in code; thin test | Dedicated test |
| F-44 | FIXED_NOT_FULLY_VERIFIED | NON_BLOCKING_GAP | Shipment-scoped book key; thin cross-shipment test | Optional test |
| F-45 | FIXED_NOT_FULLY_VERIFIED | NON_BLOCKING_GAP | Cancel-after-deliver / cancelled tracking guards; thin tests | Optional tests |
| F-52 | PARTIALLY_FIXED | PRODUCT_DECISION | Manual receipts intentionally repeatable | Owner keep or add idempotency |
| F-57 | PARTIALLY_FIXED | NON_BLOCKING_GAP | Job lock fixed; EXCLUDED/FAILED unused | Product whether to wire statuses |
| A-01..A-04, A-07, A-09, A-10, A-12, A-13, A-19, A-20, A-22, A-26, A-32 | FIXED_NOT_FULLY_VERIFIED | NON_BLOCKING_GAP | Code + Vitest/HTTP; missing browser/device/packing evidence | AE browser / pilot as needed |
| A-08, A-11, A-14, A-17, A-18, A-21, A-27..A-31, A-33..A-35 | PARTIALLY_FIXED | NON_BLOCKING_GAP (A-14/A-17 partly PRODUCT_DECISION) | Remaining UX polish / search / home/tag stepper / narrow-screen SR | Incremental UX assignments; not stability blockers |
| A-05, A-06, A-15, A-16, A-23..A-25 | FIXED_AND_VERIFIED | VERIFIED_CLOSED | AB + specs | None for gate |

**BLOCKER findings:** none.

---

## 10. External dependencies

1. Production / approved-sandbox **Myntra** credentials, seller permissions, base URL, rate limits, partner behavior.
2. Verified **callback / order-response schemas** and signature contracts (F-21, F-34).
3. Verified **line/packet mapping** for RTD / cancelItems / dispatch linkage (F-36).
4. Live **courier** providers and label printers (beyond MANUAL/MOCK).
5. **Seller operational acceptance** sign-off (`docs/seller-workflow-validation.md` §10 blank).
6. **Multi-replica / shared object storage** if HA is required (P2-11).
7. Amazon / Flipkart adapters (roadmap; out of scope for this gate).

---

## 11. Product decisions required

| ID | Decision needed | Safety if undecided | Needed before AE/AF/AG/AH? |
|---|---|---|---|
| F-22 | May ON_HOLD confirm without reopen? | Current ARCHITECTURE allows it; safe if intentional | Before changing order transitions |
| F-36 | When to link RTD/cancelItems to internal orders | Unlinked is fail-safe (no wrong mutations) | Before production Myntra claim |
| F-52 | Keep repeatable manual receipts? | Safe; operators can double-receive stock | Before inventory policy freeze |
| A-14 / A-17 | Home as work queue vs admin; Tag Loop portal handoff UX | UX only | Before seller UX freeze |
| P2-11 | Accept single-instance pilot topology? | Required for current ops model | Before multi-node deploy |
| Role matrix | Third “approver” role? | Current OWNER/MEMBER safe | Only if org requires it |

AD does **not** invent owner answers.

---

## 12. Explicit blockers

**None** for declaring application stability under documented limitations.

Items that **block production launch / HA**, but not this gate:

- F-21 / F-36 / live courier / seller sign-off / multi-replica redesign.

---

## 13. Final decision

### `PASS_WITH_DOCUMENTED_LIMITATIONS`

**Explanation:** AC verified builds/tests, Flyway V21 (NOT NULL idempotency), and core regressions on `ad973a0`. Audit tables show **zero OPEN** findings. No critical/high security, tenant-isolation, or core data-integrity defect remains unresolved. Remaining PARTIAL / FNFV / DEFERRED / PRODUCT items are classified above as non-blocking gaps, external dependencies, product decisions, or safe deferrals. Production Myntra, live couriers, and seller acceptance are explicitly **out of scope** for a PASS and remain limitations.

Not a bare `PASS` because those limitations and verification gaps are material to production readiness. Not `FAIL` because no stability **BLOCKER** remains.

### Gate checklist

| Required to pass | Met? |
|---|---|
| No unresolved critical security / tenant isolation | Yes |
| No known critical inventory / business-data integrity defect | Yes (P2-2 residual = non-blocking) |
| Core supported workflows have meaningful automated regression | Yes |
| Important failures observable / recoverable | Yes (partial exception coverage noted) |
| No known serious duplicate side effects from retries | Yes (V21 + sync/inbound guards) |
| Backend/frontend builds & tests green on verified revision | Yes (AC) |
| Fresh DB migration chain verified | Yes (V21) |
| Production configuration fails closed where required | Yes |
| Operational constraints documented | Yes (ops + this doc; V18→V21 doc fix) |
| Remaining open findings classified | Yes (0 OPEN; all residual classified) |

---

## 14. Suggested follow-ups (not part of AD implementation)

| Suggested assignment | Scope |
|---|---|
| AE (optional) | Guard inventory `reserve` against existing order UUIDs (close P2-2 remainder); thin integrity tests (F-42/F-44/F-45) |
| AF | Browser / packing-station / a11y evidence for A-20/A-21/A-32/F-39 |
| AG | Production Myntra schema + callback apply design (after partner contract) |
| AH | Real-seller acceptance checklist execution |

Do not treat AG/AH as prerequisites for this stability gate.
