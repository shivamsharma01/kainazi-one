# Architecture decision: Modular Monolith (Phase 1)

> **Superseded as the primary architecture document.** Current layout, packages, schema, and APIs are in [ARCHITECTURE.md](../ARCHITECTURE.md). Delivery phases are in [roadmap.md](roadmap.md).
>
> This file is retained for historical context: why the project chose a modular monolith for the Myntra-first MVP, and the early Cursor instruction style. Useful principles that remain in force are summarized under **Architectural principles** in ARCHITECTURE.md.

**Historical status:** Agreed direction for the Myntra MVP and early multi-channel growth.  
**Stack assumption:** Spring Boot + Angular, single deployable backend until extraction is justified.

---

## Why not microservices for Phase 1 (historical)

| Approach | Verdict for Myntra MVP |
| --- | --- |
| Classic “ball of mud” monolith | Easy now, painful later |
| **Modular monolith** | **Chosen** — one deploy, clear boundaries |
| Microservices from day one | Too much DevOps/network complexity for one channel |

Microservices can wait until a module needs independent scale, team ownership, or release cadence.

**Phase path (historical intent):** Modular monolith (Myntra) → same shape (+ Amazon/Flipkart adapters) → warehouse/returns modules → **selective** service extraction only if needed.

The repository has since shipped inventory, orders, fulfillment, returns, shipping, marketplace foundation, Myntra PPMP V4, Tag Loops, and order operations inside that modular monolith—still one deployable.

---

## Early Cursor instruction (historical)

> Build the Myntra MVP as a Spring Boot **modular monolith**. Isolate Myntra PPMP in `marketplace.myntra`. Keep a canonical order/fulfilment model in core modules. Do **not** add other marketplaces, microservices, or WMS/returns/finance modules unless asked. Keep boundaries clean so adapters can be added later without rewriting order lifecycle.

Amazon/Flipkart adapters and production partner configuration remain open roadmap items; see [roadmap.md](roadmap.md).
