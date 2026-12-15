# Manual test results — Assignment AH

**Run ID:** `MTR-20261214-01`  
**Application revision:** `ad973a0` (docs HEAD at start of run: `a456359`)  
**Started:** 2026-12-14  
**Environment:** local Compose MySQL 8.4 · backend `:8081` · frontend `http://localhost:4200` · profile `local`  
**DB choice:** Reused existing Compose volume (not wiped with `down -v` for this run)  
**Current position:** **Group C — Catalog** — next **CAT-P1-01**  

Companions: [manual-test-plan.md](manual-test-plan.md) · [manual-test-data.md](manual-test-data.md) · [manual-test-defects.md](manual-test-defects.md) · [manual-test-evidence-index.md](manual-test-evidence-index.md)

---

## Summary counts (update as we go)

| Status | Count |
|---|---:|
| PASS | 9 |
| FAIL | 0 |
| BLOCKED | 0 |
| NOT_APPLICABLE | 0 |
| NOT_RUN | (remainder) |
| IN_PROGRESS | 0 |

---

## Results by case

| Test ID | Status | Date | Actual (short) | Tech verification | Notes |
|---|---|---|---|---|---|
| ENV-P0-01 | PASS | 2026-12-14 | MySQL up | `docker compose ps` healthy | Reused volume |
| ENV-P0-02 | PASS | 2026-12-14 | Backend up | liveness/readiness UP | |
| ENV-P0-03 | PASS | 2026-12-14 | Frontend :4200 | HTTP 200 | |
| ENV-P1-01 | NOT_RUN | | | | Only if wipe mid-run |
| AUTH-P0-01 | PASS | 2026-12-14 | Register + logout + login; Home | Screenshot `evidence/auth and login/login.png` | OWNER-A = shivam@gmail.com |
| AUTH-P0-02 | PASS | 2026-12-15 | Wrong password → `Invalid email or password` | User report | |
| AUTH-P0-03 | PASS | 2026-12-15 | Refresh while logged in keeps session | User report | |
| AUTH-P0-04 | PASS | 2026-12-15 | OWNER created MEMBER; MEMBER login OK | User report | Record MEMBER email when convenient |
| AUTH-P0-05 | PASS | 2026-12-15 | MEMBER cannot create channels; message about asking owner | User report | Matches OWNER-only channel admin |
| AUTH-P1-02 | PASS | 2026-12-15 | OWNER sees Courier configs; MEMBER does not | User report | Path: Shipping header, not sidebar |
| AUTH-P0-06 | NOT_RUN | 2026-12-15 | User reported wrong-password message | — | That result is AUTH-P0-02 (already PASS). True P0-06 = cross-tenant data isolation with second company — deferred |
| AUTH-P1-01 | NOT_RUN | | | | Inactive member |

---

## ID map (logical → actual)

| Logical ID | Actual value | Notes |
|---|---|---|
| T-A / OWNER-A | Company **Kainazi**; **Shivam Sharma**; **shivam@gmail.com**; OWNER | |
| MEMBER-A | Created via Home invite; login succeeded | Email TBD if not recorded |
| T-B / OWNER-B | — | Needed for AUTH-P0-06 |

---

## Session log

| When | Event |
|---|---|
| 2026-12-14 | ENV-P0-01..03 PASS; AUTH-P0-01 PASS |
| 2026-12-15 | AUTH-P0-02..05 PASS; AUTH-P1-02 clarifying courier UI path |
| 2026-12-15 | AUTH-P1-02 PASS; logged UX-001..003 (Home/Marketplace) — deferred fixes per AH |
| 2026-12-15 | AUTH-P0-06 deferred (user’s wrong-password check ≠ isolation); starting Group C |
