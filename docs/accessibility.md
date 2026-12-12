# Accessibility and responsive usability

Assignment L improvements for Kainazi One’s Angular shell and operational screens. Goal: WCAG 2.2 AA where practical without redesigning the product.

## Navigation and focus

- Skip link (“Skip to main content”) is the first focusable control in the authenticated shell.
- Main landmark `#main-content` is focusable (`tabindex="-1"`) and receives focus after route changes.
- On viewports ≤960px, the primary nav is a modal drawer:
  - Closed drawer uses `inert` + `aria-hidden` + CSS `visibility`/`pointer-events` so links are not keyboard-reachable.
  - Opening moves focus to the in-drawer Close control.
  - Tab cycles inside the drawer; Escape and Close restore focus to Menu.
  - Backdrop click closes and restores focus.

## Responsive tables

Shared utilities `.col-secondary` (hidden ≤960px) and `.col-tertiary` (hidden ≤640px) apply to orders, inventory, fulfillment, shipping, returns, and exceptions. Identity, status/urgency, and primary actions stay visible. Desktop density is preserved above those breakpoints.

## Forms and row controls

- Pick Save/Complete buttons and receive quantities include row-specific accessible names.
- Return inspection fields include the item id in the visible label.
- Tag Loop assignment fields already use `sr-only` labels (F/G).

## Feedback and contrast

- `app-alert` sets `aria-live` (`assertive` for `role="alert"`, `polite` for status).
- Focus indicators use a solid accent outline plus the focus ring (not shadow-only).
- Accent hover and warning badge ink were darkened for AA contrast with inverse/subtle backgrounds.
- Neutral status badges use ink (not muted) for small uppercase text.

## Automated tests

Vitest covers:

- Skip link and main landmark presence.
- Drawer open focus, Escape restore, Tab wrap, inert when closed.

No axe dependency was added; shell focus behavior is asserted directly.

## Manual checks (recommended)

| Viewport | Screens | Checks |
| --- | --- | --- |
| 1440×900 | Shell, Orders, Inventory | Skip link, focus ring, table density |
| 1024×768 | Orders, Fulfillment | Secondary columns may hide; actions reachable |
| 768×1024 | Shell drawer, Exceptions | Drawer Escape/trap; Resolve labeled |
| 390×844 | Orders, Shipping, Returns | No page overflow; Menu drawer; primary columns |
| 320×700 | Orders, Inventory | Identity + status + action path remain usable |

Also: keyboard-only pass through login → Home work queues → Orders bulk bar → Fulfillment pick → Returns receive.

## Remaining limitations

- Not every catalog/channel form migrated to `parseApiError` (ops returns/lists prioritized).
- Myntra multi-row labels still use generic “SKU”/“Quantity” text without SKU value in the accessible name on every row.
- Dense tables may still scroll slightly when many priority columns are required for safe ops.
- No automated contrast CI; tokens were adjusted by inspection.
- Light theme only (`color-scheme: light`).
