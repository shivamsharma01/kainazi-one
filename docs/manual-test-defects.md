# Manual test defects — Assignment AH

> Genuine application defects only. Documented limitations are not defects unless behavior differs from the documented limitation.

**Run:** `MTR-20261214-01` · App revision `ad973a0`

| Defect ID | Test ID | Severity | Title | Status |
|---|---|---|---|---|
| UX-001 | Home / AUTH-P0-04 context | Low | Home card repeats company name already shown in shell footer | Open — fix deferred (AH no code changes) |
| UX-002 | Home / AUTH-P0-04 context | Medium | MEMBER still sees “Add a team member” panel with owner-only message | Open — fix deferred |
| UX-003 | Marketplace | Medium | “Myntra console” always shown on Marketplace even with no MYNTRA channel | Open — fix deferred; product rule: gate on tenant having MYNTRA connection |

---

## Defect details

### UX-001 — Duplicate company name on Home

- **Expected (owner feedback):** Shell footer already shows org name; Home should not also lead with company name under the greeting/profile block.
- **Actual:** Home profile card shows `tenantName` prominently (`home.html`).
- **Notes:** User phrased as “Good morning ${name}” — current copy may differ; intent is no extra org name in the main Home header area.

### UX-002 — Hide member-invite area for MEMBER

- **Expected:** MEMBER must not see the add-member section at all (not a disabled/explanation panel).
- **Actual:** MEMBER sees “Only an owner can add people to this company.”
- **Impact:** Clutter / confusing affordance; permission is already correct.

### UX-003 — Myntra console visibility

- **Expected:** Marketplace “Myntra console” (and Myntra-centric entry) only when this tenant has at least one **MYNTRA** channel connection. Tenants with only MOCK / other channels (or none) should not see Myntra UI.
- **Actual:** `marketplace-ops.html` always links “Myntra console” (`routerLink="/marketplace/myntra"`).
- **Handle carefully:** Do not remove Myntra for tenants that use it; gate on channel type presence. Amazon/Flipkart placeholders remain separate.
