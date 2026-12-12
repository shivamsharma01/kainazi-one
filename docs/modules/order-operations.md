# Order Operations

Seller-facing order management, bulk actions, fulfillment batches, consolidated picklists, exceptions, and activity timeline for Kainazi One (Phase 6).

## Reuse boundaries

| Concern | Source of truth |
| --- | --- |
| Order / line persistence | `com.kainazi.one.order` (`SalesOrder`, `OrderItem`) |
| Canonical order status | `OrderStatus` — do not add a parallel enum |
| Picking / packing / dispatch | `com.kainazi.one.fulfillment` (`FulfillmentStatus`, `PackageStatus`) |
| Reservations / stock | `com.kainazi.one.inventory` |
| Marketplace ingest | `OrderService.createChannelImport` + marketplace sync |
| Myntra PPMP V4 | `com.kainazi.one.marketplace.myntra` — no second client |
| Channel / warehouse mappings | existing channel and warehouse modules |

Package `com.kainazi.one.orderops` holds batches, exceptions, picklists, enriched ops views, and activity recording. It must not duplicate order creation or inventory math.

## Canonical lifecycle

Internal **order** statuses remain:

`NEW` → `ON_HOLD` ↔ `NEW` → `CONFIRMED` → `PROCESSING` → `PARTIALLY_FULFILLED` → `FULFILLED`, plus `CANCELLED` from eligible states.

PPMP operational labels map to existing models (display only):

| PPMP-oriented label | Internal representation |
| --- | --- |
| New | `OrderStatus.NEW` |
| On hold | `OrderStatus.ON_HOLD` |
| Processing | `CONFIRMED` / `PROCESSING` |
| Picking / Packing | `FulfillmentStatus` on the fulfillment |
| Ready to Dispatch | Packed packages eligible for Myntra RTD — not a separate order status |
| Ready to Ship | After successful RTD + tracking; driven by Myntra/shipping, not a list-button alone |
| Shipped / Delivered | Shipping / Myntra packet events — never from an unverified callback alone |
| Cancelled | `OrderStatus.CANCELLED` |
| Exception | Open row in `order_exceptions` (orthogonal flag) |

Rules:

- Marketplace status ≠ internal fulfillment status.
- Do not transition from unverified external events.
- Do not mark Ready to Ship before successful RTD.
- Do not mark Shipped merely because a user clicked a button.
- Partial line processing is allowed via fulfillment quantities and `PARTIALLY_FULFILLED`.
- Cancellation stays consistent with order transitions and Myntra seller-cancel eligibility when outbound cancel is used.

## SLA

Optional `orders.sla_deadline`. List filters and row indicators use `OK` / `DUE_SOON` / `OVERDUE` / `NONE` (due-soon window is configurable; default 4 hours).

## Bulk actions

Supported where business rules allow (preview before execute):

- Confirm / hold / release hold / move to processing / cancel
- Assign warehouse (eligible open orders; per-order validation)
- Add to fulfillment batch
- Export selected (metadata only; no secrets)

Each order (and line where relevant) is validated independently. Mixed eligibility returns eligible, ineligible, and reasons. One failure must not mark the whole selection successful.

Bulk RTD is **not** implemented as a single unvalidated multi-order call; RTD remains line-validated via the Myntra adapter.

## Batches

A `fulfillment_batches` row groups eligible orders for one warehouse.

- Statuses: `OPEN`, `PROCESSING`, `COMPLETED`, `CANCELLED`
- Membership changes are transactional
- Reject: cancelled orders, warehouse mismatch, already in another active batch, cross-tenant access
- Remove allowed only while batch is `OPEN`

## Consolidated picklists

Generated from batch membership: aggregate quantity by SKU/warehouse with product description, order count, order references, and derived pick status. Printable HTML/text is available. Myntra Bulk Order Tag Loops Excel preparation lives under the Myntra marketplace area (`/marketplace/myntra/:connectionId/tag-loops`); see [docs/integrations/myntra-ppmp-v4.md](../integrations/myntra-ppmp-v4.md).

## Exceptions

Queue types include unmapped SKU/warehouse, invalid payload, duplicate external order, inventory unavailable, on hold, fulfillment failure, marketplace sync failure, ambiguous marketplace result, and other.

Each exception has tenant, optional order, type, description, resolution status, and history. Non-idempotent marketplace operations are not auto-retried without reconciliation.

## Timeline

`order_activity_events` records operational events (import, hold, batch, picklist, fulfillment changes, RTD outcomes, cancellation, exception resolve) with actor and sanitized metadata. Credentials, tokens, and sensitive customer fields are never logged. Raw marketplace payloads stay out of the normal order UI.

## Integration boundary

- Inbound Myntra callbacks without verified schemas remain raw-only.
- Order ingest uses verified fixtures / `createChannelImport` with idempotency and tenant ownership checks.
- Simulator-only Myntra controls stay MOCKIFY-scoped.

## Frontend routes (target)

- Enhanced `/orders` management list
- `/orders/:id` detail with timeline and exceptions
- `/order-ops/batches`, `/order-ops/batches/:id`, picklist view
- `/order-ops/exceptions`

## Outstanding limitations

- Amazon / Flipkart order ops out of scope
- Unverified Myntra callback → order mapping still blocked
- Settlement, refunds, advanced WMS, Kafka not in scope
