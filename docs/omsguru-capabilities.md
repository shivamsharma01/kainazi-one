# OMSGuru capability dossier (competitive capture)

**Purpose:** Internal competitive intelligence for designing a Myntra-focused order-ops tool. Capture only—do not copy OMSGuru UI assets or proprietary content into a product.

**Sources:**
- Public product pages (OMS / IMS / returns / Shopify listing) → tag `public-doc`
- Screen recordings (Dec 5, 2026 Meet demo, tenant ATHREE FOOTWEAR LLP) → tags `demo-confirmed` / `demo-detail-beyond-public`
  - Short: `2026-12-05 13-35-27.mkv` (~3.2 min)
  - Long: `2026-12-05 13-39-43.mkv` (~47.7 min)
- Public baseline draft: `osm/docs/omsguru-public-baseline.md`
- Demo videos (retained): `osm/videos/`
- Intermediate extract artifacts (audio/frames/transcripts/venv) were removed after synthesis into this dossier.

**Evidence tags:** `public-only` | `demo-confirmed` | `demo-detail-beyond-public`

---

## 1. Product snapshot

OMSGuru is a **multichannel seller OMS/IMS** for Indian marketplace sellers. Hosted at `client.omsguru.com`. Vendor: OMSGuru Solutions Pvt. Ltd. (Ahmedabad).

**Public pricing (confirm commercially; not definitive customer rates):**
- Company pricing page: “as low as **₹0.75\*** per order” ([omsguru.com/pricing](https://www.omsguru.com/pricing/)).
- Shopify app listing: free to install + **₹2 per order processed** ([apps.shopify.com/omsguru](https://apps.shopify.com/omsguru)).

Homepage also advertises (beyond the demo): payment reconciliation, returns + mobile claims, WMS purchasing (PO / gate pass / GRN / barcodes / stock transfer / FIFO / expiry), GST + Tally/Busy, P&L, multi-user roles, 3PL shipping, supplier/B2B customer management.

Observed demo tenant: **ATHREE FOOTWEAR LLP**, warehouse/company context **DEFAULT 314947**, channel **Myntra PPMP 81786**, plus concurrent browser tabs for Meesho, Flipkart, JioMart, Amazon seller portals.

**Positioning vs Kainazi Woo/Dokan pilot:** OMSGuru is a **seller-side multichannel fulfillment hub**. Kainazi’s current pilot is a **marketplace operator** (own storefront + Dokan vendors)—different job. A competing Myntra OMS would be a new product line, not an extension of the Woo marketplace pilot.

**Related docs:** plain-language feature brief `product-features-plain-language.md`; external assessment DOCX `omsguru_competitive_product_assessment.docx` (aligns with this dossier; adds UX/nav/automation roadmap—see §10).

---

## 2. Capability map

| Capability | Tag | Notes |
| --- | --- | --- |
| Multichannel order sync into one grid | `demo-confirmed` | Myntra orders with channel logo + PPMP id; Fetch/Sync actions |
| Status pipeline: Unfulfillable → New → Packed → Ready To Ship → Cancelled / All | `demo-detail-beyond-public` | Exact tab model + counts |
| Bulk actions per stage (Sync / Pack / Fetch / Update Fulfillable / Create Batch; Dispatch / Download Documents; Confirm Shipment) | `demo-detail-beyond-public` | Color-coded action bar |
| Batch creation (`2026-12-05-2`) with toast success | `demo-confirmed` | Aligns with public “batch-wise processing” |
| SLA date + live countdown (“in N minutes”) | `demo-detail-beyond-public` | Public mentions SLA priority; demo shows countdown UI |
| Tag Loop Required + MP… serial entry | `demo-detail-beyond-public` | Plastic tags from Myntra; per-item; sheet bulk update OR order-detail paste |
| Bulk update tag loops (async file job) | `demo-detail-beyond-public` | Can fail if non-sequential; then use single-order flow |
| TYPE filter Simple / Combo / Multiproduct | `demo-detail-beyond-public` | Spoken distinction imperfect; UI filter confirmed |
| Ops cut-off (~2 PM) before dispatch | `demo-detail-beyond-public` | Spoken warehouse practice |
| Ready-to-Ship scan → courier handheld sync | `demo-detail-beyond-public` | Spoken; UI has Ready To Ship / Confirm Shipment |
| Order detail: COD amt, net profit, pack log, scan field | `demo-detail-beyond-public` | |
| Download Documents (labels/invoices) with wait modal | `demo-confirmed` | Public: bulk invoice + labels |
| Manifest close reminder banner | `demo-confirmed` | Public: manifest gen; demo shows “N Manifests yet to be closed” |
| Couriers EK_E2E / AWS / SFX_4PL; AWB MYEP/MYEC/SF | `demo-detail-beyond-public` | |
| Inventory SKUs: HSN, package type, buffer/blocked, combo flag, oversold tab | `demo-confirmed` | Matches IMS marketing |
| Conservative inventory sync settings (split by sales priority, process in-stock only, rack vs direct stock) | `demo-detail-beyond-public` | Settings screen |
| Import Data (typed bulk upload) | `demo-confirmed` | |
| Dashboard: Shipping / New / Return Issues / Problem + earnings chart | `demo-confirmed` | |
| Pack Logs / Picklists / Dispatch Logs / Quick Dispatch / Validate Packing / Scan Returns (nav only) | `demo-confirmed` | Subnav labels; deep flows not fully walked |
| Returns mobile/scan/claims | `public-only` | Marketed; not exercised in these recordings |
| Offline POS / BOPIS | `public-only` | Not shown |
| Tally/Busy / GST reports | `public-only` | Not shown (payment Excel files opened outside OMS) |
| Picklist sort by rack/name/SKU | `public-only` | Nav has Picklists; sort UX not shown |
| Channels: Amazon, Flipkart, Meesho, Myntra, Ajio, Shopify, Woo… | `public-doc` + partial `demo-confirmed` | Demo actively on Myntra; other portals open in browser |

---

## 3. Myntra order-processing SOP (reconstructed)

Tenant practice as shown for footwear (ATHREE) on **Myntra PPMP**. UI times from long-MKV frames (~12s/frame) and wall clock; speech times from `long-transcript.md` (Whisper small, EN; Meet audio noisy—prefer UI when speech conflicts).

### 3.1 Daily posture

1. Open OMSGuru Orders; set warehouse **DEFAULT 314947** (or “all companies”).
2. Watch **SLA Date**—ops cut-off discussed as **2:00 PM**; if missed, they do not dispatch (speech ~38:00–38:18).
3. Note open-manifest banner on Ready To Ship if present.

### 3.2 Ingest / prioritize (New)

| Step | Action | Evidence |
| --- | --- | --- |
| 1 | Go to **New** (`/orders/newOrders`). | UI long start; speech 00:00 |
| 2 | **Fetch New Orders** / **Sync Selected Orders**. | UI buttons |
| 3 | Filter **TYPE**: Simple = one line item; Combo = qty ≥2 same SKU; Multiproduct/Multiitem = different SKUs (demo explanation imperfect but filter exists). | speech 00:24–01:03; UI TYPE filter |
| 4 | Prioritize by SLA countdown. | UI short/long |
| 5 | Optional **Update Fulfillable Status**. | New action bar |
| 6 | Select orders → **Create Batch** → toast success → Batch ID e.g. `2026-12-05-2`. | UI ~f15; speech 02:25–02:42 |

Order payload (IDs, etc.) said to arrive via **Myntra API** into OMS (speech ~37:25–37:28).

### 3.3 Tag loop / pack prep (Myntra-specific) — highest demo detail

Physical **plastic tag loops** purchased from Myntra; each item needs its own code (`MP…`). OMS shows **Tag Loop Required** until filled.

| Step | Action | Evidence |
| --- | --- | --- |
| 7 | After batch: prepare tag data—download OMS/pack sheet columns + Myntra template; paste SKU/order fields; **manually** fill barcode/tag serial column (ops uses spreadsheet). | speech 40:00–40:40; UI f51 sheet |
| 8 | Prefer **sequential** MP numbers for a batch. Bulk file upload “bulk update tag loops” (async toast; can take minutes; demo saw failure after ~10 min once). | speech 11:27–12:02; 43:15–43:49 |
| 9 | If serials are **non-contiguous**, do **not** batch—process **single** orders or batch will fail. | speech 43:31–43:49 |
| 10 | Alternate: open order detail → paste/scan tag into line field (“put tag number here”); packet also carries SKU ID. | speech 14:56–15:34; UI f81 |
| 11 | Distinguish **tag number** vs **shipment/AWB** number—labels need the right ids before print. | speech 18:28–18:46 |

**Competitor opportunity called out live:** UI that accepts a **starting serial** and auto-increments across the batch, with edit override (speech 40:48–41:13, 43:06–43:13).

### 3.4 Pack → documents → dispatch

| Step | Action | Evidence |
| --- | --- | --- |
| 12 | **Pack Orders** from New → **Packed** (invoice `I0627AF…`, courier e.g. `EK_E2E` / “E-kart E2E”, AWB `MYEP…`). | UI f71–f91; speech 19:34–19:38 |
| 13 | **Download Documents** before dispatch (labels/invoices); wait modal. | UI f101; speech 41:06; short ~02:12 “when the label is generated” |
| 14 | Do **not** dispatch until labels/ids ready. | speech 19:50; short pack→label→dispatch |
| 15 | **Dispatch Orders** → Ready To Ship. | Packed action bar |

### 3.5 Ready to ship / courier handover / manifest

| Step | Action | Evidence |
| --- | --- | --- |
| 16 | **Ready To Ship**: Confirm Shipment + Download Documents; close manifests (“N Manifests yet to be closed”). | UI long f1 |
| 17 | Courier pickup / handheld: scan packages in Ready-to-Ship so data **syncs to courier device**; if not forwarded, boy cannot scan. | speech 38:35–38:57 |
| 18 | Export **Pack Logs** for reconciliation (Delivered / In Transit / Return In / Cancel In). | UI f20–f26; speech 35:58–36:15 |

### 3.6 Adjacent ops shown

- Inventory: channel listing, unmapped listing, warehouse inventory, product (speech ~30:38–30:51); HSN/package/buffer UI f121–f131.
- Client settings: conservative sync / in-stock-only / rack vs direct stock — f171.
- Import Data — f61.
- Tool framed as multichannel (Myntra, Flipkart, Meesho…) — speech ~26:17–26:19.
- External Meesho reconcile / payment Excel mid-demo.

### 3.7 Happy-path summary

```
Fetch/Sync → New (filter TYPE + SLA) → Create Batch
  → Assign Tag Loops (sequential MP… via sheet bulk update OR single order entry)
  → Pack Orders → Download Documents (label/invoice) → Dispatch
  → Ready To Ship → Confirm / Manifest close → courier device scan
  → Track via Pack Logs / channel sync
```

---

## 4. UI / object inventory

### Modules (sidebar)

Dashboard · Orders · Inventory · Purchase · Channel · Company · Reports · Settings · Import Data · FAQ · Tickets · What’s New

### Orders subnav (labels observed)

New Orders · Packed Orders · Ready to Ship Orders · Quick Dispatch · Pack Logs · Recent Shipping Labels · Picklists · Dispatch Logs · Validate Order Packing · Download Manifest · Ship Orders · Returns · Scan Returns on Delivery · Scan AWB - Print Retail

### Status tabs

Unfulfillable · New · Packed · Ready To Ship · Cancelled · All Orders

### Primary buttons by tab

| Tab | Buttons |
| --- | --- |
| New | Sync Selected Orders, Pack Orders, Fetch New Orders, Update Fulfillable Status, Create Batch |
| Packed | Sync Selected Orders, Dispatch Orders, Download Documents |
| Ready To Ship | Sync Selected Orders, Confirm Shipment, Download Documents |

### Grid fields (dense)

Channel, Order ID / SubOrderID, Invoice, Type, Custom, Scan & Pack, Packet QR, Validated, Order Date, Buyer, State, Category, SKU / Listing SKU / Brand / Title, Qty, Batch ID / Time, Courier, AWB, SLA Date, Net Tax, Expected Payout, status tags (Tag Loop Required, PACKED)

### Order detail fields

Invoice, Order ID, Order Date, Shipment Tracker, Net Profit, Net Payment Rcvd, Channel, Company, Payment Mode (cod), Collectible COD Amt, Warehouse, SLA Date, Pack Log, Ship To, line SKU + scan input

### Inventory

Tabs: All / In Stock / Out Of Stock / Over Sold · fields: SkuCode, Name, Is Combo, Sync Mode, HSN, Status, Category, Package Type, In Stock, Blocked, Buffer

---

## 5. Data & integrations implied

| Domain | Observed / claimed |
| --- | --- |
| Marketplaces | Myntra PPMP (demo); public + bookmarks: Flipkart, Meesho, Amazon, JioMart, Ajio, Shopify, Woo… |
| Identifiers | Channel order UUID, SubOrderID, OMS invoice id, Batch ID, Pack Log Id, Tag Loop MP…, AWB |
| Couriers | EK_E2E, AWS (Myntra), SFX_4PL |
| Inventory | Multi-warehouse selector; buffer/blocked; combo; HSN; package type codes |
| Documents | Bulk PDF labels/invoices; manifests; retail vs barcode return labels (settings tip) |
| Money | Expected payout, net tax, COD collectible, net profit on order; external payment referral Excel |
| Accounting | Tally/Busy claimed publicly—not demoed |

---

## 6. Competitive implications

### Must-have for a Myntra-focused OMS MVP

1. **Channel order ingest** with Order + SubOrder + SLA deadline + countdown.
2. **Pipeline statuses** at least New → Packed → Ready to Ship (+ Cancelled / Unfulfillable).
3. **Batch** create + attach orders; pack action that allocates invoice/AWB/courier.
4. **Tag Loop Required** workflow (flag + capture MP serial against SKU/order).
5. **Bulk Download Documents** (invoice + shipping label) and **Dispatch / Confirm Shipment**.
6. **Manifest** create/close reminder.
7. **SKU master** with HSN, package dims, stock/blocked/buffer; refuse pack if OOS (`Process InStock Orders Only` pattern).
8. COD + expected payout visibility on order.

### Nice-to-have (multichannel breadth)

- Same pipeline for Meesho/Flipkart/Amazon in one grid.
- Conservative multi-channel stock split by sales priority.
- Returns scan/claim mobile flows.
- Picklists by rack; Quick Dispatch; Pack Logs analytics.
- Accounting export (Tally/Busy).

### Differentiation ideas (vs OMSGuru; vs Kainazi pilot)

- **Kainazi Woo/Dokan** remains buyer-facing marketplace; do **not** conflate with seller OMS.
- Differentiate with: cleaner Myntra-first UX (less dense grid); **start-serial + auto-increment tag loops** (explicitly desired in demo ~40:48–41:13); fewer Excel paste steps; stronger exception queue (dashboard “Return Issues 186 / Problem Orders”); transparent pricing vs ₹2/order; open API for warehouse scanners.
- Avoid copying OMSGuru visual design, copy, or proprietary document layouts.

### Legal / product caution

Use this dossier for **internal analysis only**. Do not reproduce OMSGuru screens, logos, or proprietary PDFs in a shipping product.

---

## 7. Evidence log

| Ref | Source | What |
| --- | --- | --- |
| P1 | https://www.omsguru.com/order-management-system/ | OMS marketing: bulk, batches, picklists, labels, manifests, SLA |
| P2 | https://www.omsguru.com/inventory-management-system/ | IMS: multi-WH, buffer, combo, sync |
| P3 | https://www.omsguru.com/return-reconciliation/ | Returns/claims |
| P4 | https://apps.shopify.com/omsguru | Channels list; ₹2/order claim |
| S-* | Short MKV keyframes + `short-transcript.md` | New/Packed UI; speech pack→label→dispatch |
| L-speech 00:24–01:03 | Long transcript | TYPE Simple/Combo/Multiproduct |
| L-speech 02:25–03:00 | Long transcript | Create batch; plastic tags from Myntra |
| L-speech 11:27–12:02 | Long transcript | Bulk update tag loops job (success/fail) |
| L-speech 14:56–15:34 | Long transcript | Enter tag number on order; SKU on packet |
| L-speech 18:28–19:50 | Long transcript | Tag vs AWB; no print/dispatch until ready; EK_E2E |
| L-speech 35:58–38:57 | Long transcript | Pack log export; Myntra API; 2pm cut-off; RTS scan |
| L-speech 40:00–43:49 | Long transcript | Tag sheet paste; auto-serial idea; batch needs sequence |
| L-f1 | Long frames | Ready To Ship + manifest banner |
| L-f5–15 | Long frames | New orders, TYPE filter, Create Batch toast |
| L-f20–26 | Long frames | Pack log spreadsheet |
| L-f31 | Long frames | Dashboard + return-label tip |
| L-f51 | Long frames | Tag loop MP… sheet |
| L-f61 | Long frames | Import Data |
| L-f71–91 | Long frames | Batched New → Packed + AWB/invoice |
| L-f81 | Long frames | Order detail COD + tag scan |
| L-f101 | Long frames | Download Documents modal |
| L-f121–131 | Long frames | Inventory SKUs |
| L-f171 | Long frames | Client inventory settings |
| V | Visual UI pass (synthesized into §§2–4; raw keyframes removed) | UI pass |
| T | Speech timestamps from Whisper (synthesized into §3; raw transcripts removed) | Speech (noisy Meet; visual primary) |

---

## 8. Gaps / unknowns

Not established from these two recordings + public pages:

- Actual contracted pricing (public pages disagree: ₹0.75* vs Shopify ₹2; tiers/minimums unknown).
- Public API / webhook documentation depth; rate limits (PPMP docs exist but account access varies).
- Multi-user roles / permissions / warehouse staff accounts.
- Exact Myntra PPMP API mapping (poll vs push); confirmation/cancel semantics.
- Full returns receive → inspect → claim happy path (nav only).
- Picklist generation UX and rack sorting in practice.
- Thermal printer setup / label template customization.
- Exact Tag Loop procurement UI on Myntra Partner portal (demo: purchase tags, then spreadsheet + OMS upload).
- Reliable bulk-update tag-loop API semantics (demo job failed once).
- Auto-batch rules vs manual Create Batch.
- Whether OMS can emit sequential MP barcodes without external Excel (operators said manual today).
- Channel onboarding wizard for new Myntra seller accounts.
- Mobile app (returns) capabilities.
- Reliability/SLA of Sync/Fetch under peak (not load-tested here).

---

## 9. Competitor checklist (design use)

Use as a build checklist for a Myntra OMS MVP. Mark each: Must / Should / Later.

- [ ] Must — Myntra order sync (Order, SubOrder, SLA, buyer state, SKU, qty, COD)
- [ ] Must — Status pipeline New / Packed / Ready to Ship / Cancelled / Unfulfillable
- [ ] Must — Batch + Pack + Dispatch actions
- [ ] Must — Tag Loop Required flag + capture (single + sequential batch / start-serial)
- [ ] Must — Respect non-sequential tags → single-order path (avoid silent batch fail)
- [ ] Must — Bulk label + invoice download/print
- [ ] Must — Manifest open/close
- [ ] Must — AWB + courier display post-pack
- [ ] Must — SKU stock gate (blocked/buffer optional)
- [ ] Should — SLA countdown + filters (type/channel/SKU)
- [ ] Should — Order detail with payout/tax/COD
- [ ] Should — Pack log export
- [ ] Should — Multi-warehouse selector
- [ ] Later — Full multichannel (Meesho/FK/Amazon) in same grid
- [ ] Later — Returns scan/claims
- [ ] Later — Accounting integrations
- [ ] Later — Conservative multi-channel inventory split

---

## 10. Cross-check vs external product assessment (Dec 2026)

Reviewed `omsguru_competitive_product_assessment.docx` against this dossier + a fresh public-site pass (homepage, pricing, IMS, returns, Shopify listing).

### Agreement (keep)

- Myntra-first MVP; multichannel foundations from day one.
- Tag-loop start-serial + auto-increment as a top differentiator.
- Evidence discipline: demo vs public marketing vs proposed improvements.
- Team calendar bands for MVP / V1 / broad competitor are directionally sound for a **small product team** (not solo Cursor).
- Homepage breadth: payment reco, WMS purchasing, GST/Tally, multi-user, mobile returns.

### Corrections / nuance

| Topic | Assessment claim | Our stance |
| --- | --- | --- |
| Pricing | Notes ₹0.75 vs ₹2 discrepancy | **Confirmed** on live site (Dec 2026); treat as unverified commercial pricing. |
| Scan-to-pack | Framed as demo-observed packing check | Columns + “Validate Order Packing” **nav** confirmed; **full scan checklist flow not deeply walked** in videos—treat scan-to-pack as **MVP product requirement**, not proven OMSGuru depth. |
| Picklists | Implied as core OMSGuru order tooling | **Advertised / nav**; not exercised in demo—**Should/Later** for MVP unless warehouse requires racks. |
| Solo Cursor 3–5 mo Myntra MVP | In accompanying chat | Plausible for **integrated** MVP if PPMP access is smooth; **5–7 mo** more honest for production reliability. Visual mock with stubs: weeks, not months. |

### Extensibility note for a Myntra demo-parity MVP

Build the first release as **channel-agnostic order + inventory core** with a **Myntra PPMP adapter**:

- Canonical order / line / packet / document / stock movement models (not Myntra-only tables).
- Pluggable channel connector interface (fetch, confirm, pack/RTD, cancel, inventory push).
- Job queue for sync, document generation, tag bulk assign (idempotent + retry).
- Exception inbox + audit log as first-class, not afterthoughts.
- UI work queues by **task**, with channel as a filter—not a separate app per marketplace.

That keeps demo-scope shippable while Flipkart/Meesho/Amazon become connectors, not rewrites.

**Build approach (agreed):** Phase 1 docs and code = **Myntra MVP only**, delivered as a **modular monolith** (Spring Boot + Angular). Explicitly instruct Cursor for adapter boundaries and a canonical order model—**without** implementing other channels or microservices yet. Full principles: `architecture-modular-monolith.md`. Doc scope rules: `mvp-documentation-scope.md`.
