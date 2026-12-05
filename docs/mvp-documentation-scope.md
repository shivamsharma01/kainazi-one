# Documentation scope for Phase 1 (Myntra MVP)

**Decision:** Phase 1 product, architecture, and technical documents cover **Myntra MVP only**.

Do **not** write full OMSGuru-parity PRDs before the Myntra order flow ships. That slows delivery and confuses Cursor.

## Three documents for Phase 1

| Document | Purpose | Depth |
| --- | --- | --- |
| **Product requirements** | What the warehouse must do day one (queues, batch, tag loops, pack, labels, dispatch, manifest, basic stock) | Plain language; demo flows + agreed automations |
| **Architecture sketch** | Modular monolith, modules, canonical order, Myntra adapter boundary | Short; principles over diagrams sprawl |
| **Technical design** | Myntra order flow APIs, state machine, jobs, documents, idempotency | Focused on Phase 1 paths only |

Competitive research (`omsguru-capabilities.md`, assessment DOCX, plain-language feature catalogue) stays as **research**, not as Phase 1 build scope.

## Explicit “Not in Phase 1”

Leave these as named future scope (do not design deeply yet):

- Amazon / Flipkart / Meesho / Ajio connectors  
- Full WMS (racks, put-away, picklists, PO / GRN / gate pass, FIFO/expiry)  
- Returns mobile / claims depth  
- Payment reconciliation & Tally/Busy  
- Complex multi-warehouse allocation strategies  
- Microservices / Kafka / API gateway  

When drafting Phase 1 docs, end with a short **Not in Phase 1** section so Cursor and humans stay aligned.

## What to tell Cursor about extensibility

Tell Cursor **both**:

1. Build **only** the Myntra MVP.  
2. Keep **module boundaries** so Amazon/Flipkart can be adapters later—**without** inventing those features now.

Avoid: “make everything generic for all marketplaces.”  
Prefer: “Myntra-only behaviour, behind a marketplace port; canonical order model; no Amazon code.”

See `architecture-modular-monolith.md` for the principles to paste into architecture docs and Cursor instructions.
