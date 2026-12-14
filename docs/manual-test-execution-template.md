# Kainazi One — Manual Test Execution Template

> Copy this file (or duplicate sections into a spreadsheet) for each Assignment AH run.  
> Do not commit filled runs with secrets or real credentials.

**Companions:** [manual-test-plan.md](manual-test-plan.md) · [manual-test-data.md](manual-test-data.md)

---

## 1. Test run metadata

| Field | Value |
|---|---|
| Run ID | `MTR-YYYYMMDD-##` |
| Application revision | `ad973a0` (confirm `git rev-parse` / no later app commits) |
| Docs revision | (e.g. AF/AG commit SHA) |
| Tester | |
| Date (local) | |
| OS | |
| Browser + version | |
| Viewports used | e.g. 1440 / 768 / 390 |
| Backend URL | `http://localhost:8081` |
| Frontend URL | `http://localhost:4200` |
| DB | MySQL 8.4.x / Compose / fresh vs reused |
| Flyway version observed | expect **21** |
| Profile | `local` |
| Dataset baseline | Fresh wipe / reused from prior AH |
| Notes | |

---

## 2. Execution status values

| Status | Meaning |
|---|---|
| `NOT_RUN` | Not attempted |
| `PASS` | Expected UI + persisted results matched |
| `FAIL` | Deviation from expected; open defect |
| `BLOCKED` | Cannot run (env, missing fixture, dependency fail) |
| `NOT_APPLICABLE` | Documented limitation / feature unavailable locally |

---

## 3. Case result log (repeat per case)

| Field | Content |
|---|---|
| Test ID | e.g. `ORD-P1-03` |
| Module | |
| Priority | P0–P3 |
| Status | NOT_RUN / PASS / FAIL / BLOCKED / NOT_APPLICABLE |
| Started / finished | |
| Actual result | What was observed (UI text, statuses, quantities) |
| Expected (from plan) | Paste short expected |
| Inventory OH/R/A before | |
| Inventory OH/R/A after | |
| Related IDs | order / FF / shipment / return / sync / exception UUIDs |
| Evidence | screenshot paths, request-id, SQL note |
| Defect ID | if FAIL |
| Data reset? | Yes/No — how |
| Retest status | NOT_REQUIRED / PENDING / PASS / FAIL |
| Automation reference | from plan |

### Compact run table (optional spreadsheet columns)

`Test ID | Status | Actual (short) | Evidence | Defect | OH/R/A after | Notes`

---

## 4. Defect report template

| Field | Content |
|---|---|
| Defect ID | `DEF-###` |
| Title | Short factual title |
| Severity | Critical / High / Medium / Low (see below) |
| Priority | Fix urgency for AH wrap-up |
| Test ID(s) | |
| Application revision | |
| Reproducibility | Always / Intermittent / Once |
| Environment | browser, viewport, fresh DB? |
| Steps to reproduce | Numbered |
| Expected | From plan / handbook |
| Actual | |
| Related IDs | tenant, order, SKU, warehouse, shipment, return, sync |
| Inventory impact | OH/R/A delta if any |
| Classification | Product defect / Setup error / Environment / Documented limitation / External dependency |
| Workaround | |
| Evidence | |
| Retest | |

### Severity definitions

| Severity | Use when |
|---|---|
| **Critical** | Security/tenant leak; severe inventory corruption; data loss; core app unusable |
| **High** | Major order / fulfillment / shipping / returns flow blocked or wrong |
| **Medium** | Important feature wrong with a workable bypass |
| **Low** | Minor usability / visual / copy |

### Classification guide

| Class | Meaning | Action |
|---|---|---|
| **Product defect** | Behavior contradicts implemented rules / handbook for this revision | File DEF; fail case |
| **Setup error** | Wrong data, skipped precondition, wrong user role | Fix data; retest; do not inflate product bugs |
| **Environment** | Docker/DB/port/CORS/browser issue | Fix env; mark BLOCKED until resolved |
| **Documented limitation** | Matches stability gate / handbook (e.g. MOCK≠production, P2-2) | `NOT_APPLICABLE` or PASS-with-note if testing the limitation itself |
| **External dependency** | Needs production Myntra/courier/partner schema | `NOT_APPLICABLE` / BLOCKED; do not claim production proof |

---

## 5. Run summary (fill at end of AH)

| Metric | Count |
|---|---:|
| Total planned | |
| PASS | |
| FAIL | |
| BLOCKED | |
| NOT_APPLICABLE | |
| NOT_RUN | |
| Critical defects | |
| High defects | |
| Medium / Low | |

**P0 failures:** list IDs  
**Blocked on external systems:** list IDs  
**Data resets performed:** yes/no + when  

**Sign-off (tester):** __________________ date __________

---

## 6. Evidence naming

Suggested paths (local, not committed):

```text
evidence/MTR-YYYYMMDD-##/{TEST-ID}/{step}-{desc}.png
```

Include `X-Request-Id` from API error bodies when available.
