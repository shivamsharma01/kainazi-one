# Kainazi One delivery roadmap

This roadmap records the planned build order. Completed items are in the repository. Later phases are intent only and are not implemented yet.

## Phase 1 – Platform foundation

**Status:** Completed

- Identity & Tenant Management
- Channel Management
- Product & SKU Management

## Phase 2 – Inventory foundation

**Status:** Completed

- Warehouse Management
- Inventory Management (balances, immutable movements, reservation foundation)

## Phase 3 – Order operations

**Status:** Completed

- Order Management Core (unified order model, lifecycle, inventory reservation on confirm, bulk actions)

## Phase 4 – Fulfillment

**Status:** Completed foundation; remaining operational polish continues in later work

Completed:

- Fulfillment Core (pick, pack, dispatch, reservation consumption / on-hand deduction)
- Returns & RTO Management (customer returns, RTO, inspection, disposition, restock)
- Shipping & Courier Integration Foundation (provider abstraction, MANUAL/MOCK, booking, labels, tracking)

## Phase 5 – Marketplace & post-order

**Status:** Completed foundation

Completed:

- Marketplace Integration Foundation (adapters, credentials on channel connections, sync/events, MOCK order ingest)
- Myntra PPMP V4 (Mockify/staging contract adapter, auth, inventory, RTD, packets/documents, simulator controls; raw callback capture). See [docs/integrations/myntra-ppmp-v4.md](integrations/myntra-ppmp-v4.md). Mockify success is not production approval.
- Myntra Bulk Order Tag Loops workbook assistant (Export Pack Log import, official template, seller-confirmed sequence, generate/download/re-upload validate). Portal upload of the finished workbook remains a **manual seller action**. See Tag Loops in the Myntra integration doc.

Remaining production / channel gaps (not blocking foundation completion):

- Verified Myntra callback/order response schemas and production partner configuration
- Amazon / Flipkart adapters (official API contracts + credentials)
- Invoice generation/retrieval beyond Myntra packet documents
- Production courier adapters
- Automated inventory / fulfillment outbound jobs
- Cancellations refinements
- Refund processing
- Marketplace return synchronization beyond raw capture
- RTV beyond simulator
- Reconciliation

## Phase 6 – Order operations & operational readiness

**Status:** Completed foundation

Completed:

- Order Operations (enriched list/filters, bulk preview/actions, fulfillment batches, consolidated picklists, exception queue, activity timeline). See [docs/modules/order-operations.md](modules/order-operations.md).

Remaining operational readiness gaps:

- Dashboard and reporting
- Integration monitoring
- Automatic retries
- Error handling / audit expansion beyond order activity

## Next milestone – Product quality & production readiness

**Status:** Current focus

Prioritize seller-facing product quality and readiness—not new marketplace adapters—until the shipped foundation is trustworthy in real operations.

- Product UI/UX quality (consistent shell, operational screens, empty/loading/error patterns)
- Reliability and production readiness (hardening, observability, deployment hygiene)
- Independent engineering and QA review
- Seller-focused functional validation against real warehouse workflows

A seller demonstrating an existing external workflow (for example portal Tag Loop upload) is research input, not a completed seller pilot. Do not treat the pilot as done until Kainazi One has been validated for those workflows end to end.
