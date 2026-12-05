# OSM Guru competitive research & MVP planning

Research and planning for a Myntra-first seller operations product (inspired by OMSGuru capabilities—**not** a copy of their UI or assets).

## Contents

| Path | What |
| --- | --- |
| `docs/product-features-plain-language.md` | Non-technical feature brief |
| `docs/omsguru-capabilities.md` | Evidence-tagged capability dossier |
| `docs/omsguru-public-baseline.md` | Public-site taxonomy |
| `docs/mvp-documentation-scope.md` | **Phase 1 docs = Myntra MVP only** |
| `docs/architecture-modular-monolith.md` | **Modular monolith + Cursor principles** |
| `docs/omsguru_competitive_product_assessment.docx` | External assessment (reference) |
| `videos/` | Source demo recordings |

## Phase 1 stance

1. Document and build **Myntra order flow** first.  
2. Architecture: **modular monolith**, marketplace **adapter** for Myntra, canonical order model.  
3. Do **not** start with microservices; extract later only if needed.  
4. Tell Cursor: extensible boundaries, **no** Amazon/Flipkart code until scoped.
