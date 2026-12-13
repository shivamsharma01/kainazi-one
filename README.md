# Kainazi One

Seller operations application. This repository is a Spring Boot and Angular monorepo with a MySQL development database.

Architecture decisions, versions, and package boundaries are in [ARCHITECTURE.md](ARCHITECTURE.md). Delivery and domain docs live in `docs/`:

| Path | What |
| --- | --- |
| [docs/roadmap.md](docs/roadmap.md) | Delivery phases; Phases 1–6 complete foundations; next = UI/UX & production readiness |
| [docs/integrations/myntra-ppmp-v4.md](docs/integrations/myntra-ppmp-v4.md) | Authoritative Myntra PPMP V4 + Tag Loops contract coverage and gaps |
| [docs/modules/order-operations.md](docs/modules/order-operations.md) | Order ops lifecycle, batches, bulk actions, exceptions |
| [docs/accessibility.md](docs/accessibility.md) | Keyboard, drawer focus, responsive tables, manual a11y checks |
| [docs/operations.md](docs/operations.md) | Production env catalog, health probes, backups, deploy/rollback |
| [docs/audit-closure-register.md](docs/audit-closure-register.md) | Audit findings closure status (Opus / Fable / Astra) |
| [docs/seller-workflow-validation.md](docs/seller-workflow-validation.md) | Seller operating scenario and validation coverage |

Competitive research (not build contracts):

| Path | What |
| --- | --- |
| [docs/product-features-plain-language.md](docs/product-features-plain-language.md) | Non-technical feature brief |
| [docs/omsguru-capabilities.md](docs/omsguru-capabilities.md) | Evidence-tagged capability dossier |
| [docs/omsguru-public-baseline.md](docs/omsguru-public-baseline.md) | Public-site taxonomy |

Historical / superseded:

| Path | What |
| --- | --- |
| [docs/mvp-documentation-scope.md](docs/mvp-documentation-scope.md) | Superseded Phase 1 MVP documentation guidance |
| [docs/architecture-modular-monolith.md](docs/architecture-modular-monolith.md) | Historical modular-monolith decision; principles live in ARCHITECTURE.md |

## Prerequisites

- JDK 21. Maven must run on Java 21. If `java -version` reports 17, point `JAVA_HOME` at a JDK 21 installation before building the backend.
- Maven 3.9+ (the backend also includes the Maven wrapper).
- Node.js 22.22.3 or newer, and npm.
- Docker with Compose, for MySQL and for backend integration tests.

## Local configuration

```bash
cp .env.example .env
```

`.env` is for local values only. Do not commit it. The example file lists Compose database settings, datasource variables, `SPRING_PROFILES_ACTIVE=local`, and local-only JWT/encryption placeholders.

## Database

From the repository root:

```bash
docker compose up -d
```

MySQL 8.4 listens on port 3306. The database name, user, and password default to `kainazi`.

## Backend

```bash
cd backend
export JAVA_HOME=/path/to/jdk-21
# Load .env or export SPRING_PROFILES_ACTIVE=local so development secrets are available.
./mvnw test
./mvnw spring-boot:run
```

The API listens on `http://localhost:8081` by default (`SERVER_PORT` overrides it). Flyway applies migrations on startup. Liveness/readiness are at `/actuator/health/liveness` and `/actuator/health/readiness` (details never exposed).

Without the `local` profile, `KAINAZI_JWT_SECRET` and `KAINAZI_SECRETS_KEY` are required (at least 32 bytes each). Known development defaults are rejected when `kainazi.secrets.allow-development-defaults` is false (the default outside `local`/`test`). Use `SPRING_PROFILES_ACTIVE=prod` only with unique production secrets; never combine `local` with `prod`. Full production variable catalog: [docs/operations.md](docs/operations.md).

Useful environment variables, matching `.env.example`:

- `SPRING_PROFILES_ACTIVE` (`local` for development)
- `SPRING_DATASOURCE_URL`
- `SPRING_DATASOURCE_USERNAME`
- `SPRING_DATASOURCE_PASSWORD`
- `KAINAZI_JWT_SECRET` (at least 32 bytes; required outside the local profile)
- `KAINAZI_SECRETS_KEY` (AES key material for courier/marketplace credentials at rest; required outside local)
- `KAINAZI_SHIPPING_STORAGE` (local directory for shipping label PDFs and Tag Loop workbooks)
- `KAINAZI_CORS_ALLOWED_ORIGINS` (required in `prod`; comma-separated https origins)

## Frontend

```bash
cd frontend
npm ci
npm test -- --watch=false
npx ng serve
```

The dev server listens on `http://localhost:4200` and proxies `/api` to `http://localhost:8081`.

Open `http://localhost:4200/register` to create a company and its owner account. After signing in, open Products, Warehouses, Inventory, Orders, Fulfillment, Shipping, Returns, Channels, and Marketplace. Endpoints are described in [ARCHITECTURE.md](ARCHITECTURE.md).

## Tests

Backend unit and integration tests:

```bash
cd backend
./mvnw test
```

The integration tests start MySQL 8.4 through Testcontainers, so Docker must be running. They apply every Flyway migration through **V18** on a clean database (`FlywayMigrationFlowTest` asserts the latest version).

## Production Compose (optional)

Single-host stack (MySQL + API + nginx SPA). Secrets come from `.env.production` — never from the image:

```bash
cp .env.production.example .env.production
# edit secrets, then:
docker compose -f docker-compose.prod.yml --env-file .env.production up -d --build
```

Backup/restore scripts and single-instance limits: [docs/operations.md](docs/operations.md).

Frontend tests:

```bash
cd frontend
npm test -- --watch=false
```
