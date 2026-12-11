# Kainazi One architecture

This document records the application foundation: versions, layout, identity schema, authentication, tenancy, channels, products, warehouses, and tests. Delivery phases are in [docs/roadmap.md](docs/roadmap.md). Future module boundaries for the Myntra order flow are defined in [docs/architecture-modular-monolith.md](docs/architecture-modular-monolith.md). Phase 1 documentation scope is in [docs/mvp-documentation-scope.md](docs/mvp-documentation-scope.md).

## Versions

| Component | Version | Reason |
| --- | --- | --- |
| Java | 21 LTS | Preferred LTS. Maven on this environment already uses Temurin 21. |
| Spring Boot | 4.2.0 | Current stable line, supports Java 21. |
| Build | Maven | Backend build, with the Maven wrapper. |
| Angular | 22 | Active support, compatible with Node 22. |
| TypeScript | 6.0 (Angular 22) | Supplied by the Angular workspace. |
| Node.js | 22 | Matches the Angular 22 support range used here. |
| MySQL | 8.4 | Database for local development and integration tests. |
| Flyway | Managed by Spring Boot 4.2 | Schema migrations. Boot 4 requires `spring-boot-starter-flyway`, plus `flyway-mysql`. |

The backend is one deployable modular monolith. Channel connection metadata, the seller product catalog, and warehouses live in their own packages. Order, marketplace adapters, batch, fulfilment, document, inventory, and automation packages are not part of this application yet.

## Repository layout

```
README.md              setup and run
ARCHITECTURE.md        this document
docs/                  roadmap, research, and Phase 1 scope
docker-compose.yml     MySQL 8.4 for local development
.env.example           local configuration names
backend/               Maven module com.kainazi:kainazi-one
frontend/              Angular workspace kainazi-one
```

Applications run on the host. Compose starts only MySQL, so the backend and frontend can be built and started independently.

## Backend packages

Base package: `com.kainazi.one`.

| Package | Responsibility |
| --- | --- |
| `identity` | Company registration, login, refresh, logout, current user, owner-created members. JPA entities stay in this package. Controllers return records. |
| `security` | Security filter chain, JWT issue and validation, password hashing. |
| `tenancy` | Tenant id taken from the access token and held for the request. |
| `web` | Error body and exception handling. |
| `channel` | Tenant-owned marketplace channel connection metadata. It does not call marketplace APIs or store credentials. |
| `product` | Tenant-owned products, SKUs, and channel SKU mappings. Mappings store external identifiers only and do not publish or synchronize marketplace listings. |
| `warehouse` | Tenant-owned warehouses and channel warehouse mappings. Mappings store external location identifiers only and do not verify marketplace warehouses. |

Entities are the persistence model. There is no second domain model beside them.

## Frontend folders

Standalone Angular application with routing and SCSS. No server-side rendering. Unit tests use Vitest, the CLI default.

| Path | Responsibility |
| --- | --- |
| `src/app/core` | Auth service, HTTP interceptor, route guard |
| `src/app/features/auth` | Register and login |
| `src/app/features/home` | Signed-in view: company, user, role, sign out, and the owner-only add-member form |
| `src/app/features/channels` | Channel connection list, create and edit form, details, and activate or deactivate actions |
| `src/app/features/products` | Product list and search, product form, product details with SKUs, and SKU details with channel mappings |
| `src/app/features/warehouses` | Warehouse list with search and status filter, create and edit form, details, and channel warehouse mappings |
| `proxy.conf.json` | Dev server proxies `/api` to `http://localhost:8081` |

## Database

Shared database and shared schema. Tenant-owned rows carry `tenant_id`.

Migrations: `backend/src/main/resources/db/migration/V1__identity.sql`, `V2__channel_connections.sql`, `V3__products.sql`, and `V4__warehouses.sql`.

| Table | Contents |
| --- | --- |
| `tenants` | UUID id, name, unique slug, status, timestamps |
| `users` | UUID id, tenant id, globally unique email, password hash, display name, role (`OWNER` or `MEMBER`), status, timestamps |
| `refresh_tokens` | UUID id, user id, token hash, expiry, revoked-at |
| `channel_connections` | UUID id, tenant id, channel type, display name, optional external account id, status, timestamps |
| `products` | UUID id, tenant id, name, optional description, optional brand, status (`ACTIVE` or `ARCHIVED`), timestamps |
| `skus` | UUID id, product id, tenant id, seller SKU code unique within the tenant, optional barcode, optional variant attributes, status (`ACTIVE` or `ARCHIVED`), timestamps |
| `channel_sku_mappings` | UUID id, tenant id, SKU id, channel connection id, optional external product id, external SKU id unique within the connection, status (`ACTIVE` or `INACTIVE`), timestamps |
| `warehouses` | UUID id, tenant id, name, code unique within the tenant, optional description, address fields, optional contact fields, status (`ACTIVE` or `INACTIVE`), timestamps |
| `channel_warehouse_mappings` | UUID id, tenant id, warehouse id, channel connection id, external warehouse id unique within the connection, optional external warehouse name, status (`ACTIVE` or `INACTIVE`), timestamps |

A person belongs to one company. Login uses email and password, so the client does not send a tenant id.

Hibernate validates the schema. It does not create tables.

## Authentication and tenancy

- Access token: HMAC-SHA256 JWT, 15 minutes, claims `sub`, `tenantId`, `role`, and `email`. The secret comes from `KAINAZI_JWT_SECRET` and must be at least 32 bytes.
- Refresh token: random value, stored only as a SHA-256 hash, sent as an httpOnly `SameSite=Lax` cookie on path `/api/auth`, rotated on refresh, and revoked on logout.
- The API does not accept a client tenant header. Queries use the tenant id from the access token.
- An `OWNER` can create a `MEMBER` in the same tenant. A member who calls that endpoint receives 403.
- A user in another tenant is not readable. The API returns 404.
- Passwords are hashed with BCrypt and must be 8 to 72 characters.
- Public routes: register, login, refresh, logout, and actuator health. Other routes require a valid access token.
- CORS allows `http://localhost:4200` when the API is called directly. Local browser use goes through the Angular dev proxy.

Company slugs are derived from the company name. If a slug is already taken, a numeric suffix is appended.

## Channel management

The `channel` package owns `channel_connections`. It does not read identity repositories. Tenant id always comes from the authenticated request context.

Supported channel types are `MYNTRA`, `AMAZON`, and `FLIPKART`. Additional types can be added to the enum, the database check constraint, and the connection form without changing identity or tenant code.

A tenant may store several connections of the same channel type. When an external account id is present, it must be unique for that tenant and channel type. Blank external account ids are stored as null, and MySQL allows more than one null in that unique key.

Statuses are `PENDING`, `ACTIVE`, `INACTIVE`, and `ERROR`. A new connection starts as `PENDING`. Owners may set `ACTIVE` or `INACTIVE`. These statuses are administrative. They do not mean a marketplace account has been authorized.

| Method | Path | Access |
| --- | --- | --- |
| GET | `/api/channels?page=0&size=20` | Authenticated owner or member. Page size is 1 to 100. |
| POST | `/api/channels` | Owner |
| GET | `/api/channels/{id}` | Authenticated owner or member |
| PUT | `/api/channels/{id}` | Owner. Updates display name and external account id. Channel type stays fixed. |
| PATCH | `/api/channels/{id}/status` | Owner. Body status is `ACTIVE` or `INACTIVE`. |

Unauthenticated requests return 401. A member who creates, updates, or changes status receives 403. A connection that belongs to another tenant returns 404.

List responses contain `items`, `page`, `size`, `totalItems`, and `totalPages`.

## Product and SKU management

The `product` package owns `products`, `skus`, and `channel_sku_mappings`. Tenant id always comes from the authenticated request context. A client-supplied tenant id is ignored.

Each seller has an independent catalog. A product can have several SKUs, and each SKU belongs to one product. Seller SKU codes are unique within a tenant, including archived codes. Products and SKUs are archived rather than deleted.

A channel SKU mapping links one internal SKU to one channel connection owned by the same tenant. The same internal SKU may map to several connections. An external SKU id must be unique within one channel connection. Mapping is allowed for any connection owned by the tenant, including `PENDING` and `ACTIVE` records. Creating a mapping does not publish, synchronize, or verify the product on a marketplace.

`OWNER` and `MEMBER` can create, view, update, and archive products and SKUs, and both can manage mappings. Channel connection administration stays owner-only.

| Method | Path | Access |
| --- | --- | --- |
| GET | `/api/products?q=&page=0&size=20` | Authenticated owner or member. `q` searches product name. |
| POST | `/api/products` | Authenticated owner or member |
| GET | `/api/products/{id}` | Authenticated owner or member |
| PUT | `/api/products/{id}` | Authenticated owner or member |
| PATCH | `/api/products/{id}/archive` | Authenticated owner or member |
| GET | `/api/products/{productId}/skus` | Authenticated owner or member |
| POST | `/api/products/{productId}/skus` | Authenticated owner or member |
| GET | `/api/skus?q=&page=0&size=20` | Authenticated owner or member. `q` searches seller SKU code. |
| GET | `/api/skus/{id}` | Authenticated owner or member |
| PUT | `/api/skus/{id}` | Authenticated owner or member |
| PATCH | `/api/skus/{id}/archive` | Authenticated owner or member |
| GET | `/api/skus/{skuId}/mappings` | Authenticated owner or member |
| POST | `/api/skus/{skuId}/mappings` | Authenticated owner or member |
| PUT | `/api/sku-mappings/{id}` | Authenticated owner or member |
| DELETE | `/api/sku-mappings/{id}` | Authenticated owner or member. Removes the mapping record. |

Unauthenticated requests return 401. A product, SKU, mapping, or channel connection that belongs to another tenant returns 404.

## Warehouse management

The `warehouse` package owns `warehouses` and `channel_warehouse_mappings`. Tenant id always comes from the authenticated request context. A client-supplied tenant id is ignored.

Each seller can keep several warehouses. Warehouse codes are unique within a tenant, and different tenants may reuse the same code. Warehouses are activated or deactivated rather than deleted. Inventory rules that refuse inactive warehouses belong to a later inventory module.

A channel warehouse mapping links one internal warehouse to one channel connection owned by the same tenant. The same internal warehouse may map to several connections. An external warehouse id must be unique within one channel connection. Mapping is allowed for any connection owned by the tenant, including `PENDING` and `ACTIVE` records. Creating a mapping does not verify or synchronize a marketplace warehouse.

`OWNER` and `MEMBER` can create, view, update, and change warehouse status, and both can manage warehouse mappings. Channel connection administration stays owner-only.

| Method | Path | Access |
| --- | --- | --- |
| GET | `/api/warehouses?q=&status=&page=0&size=20` | Authenticated owner or member. `q` searches name or code. `status` filters `ACTIVE` or `INACTIVE`. |
| POST | `/api/warehouses` | Authenticated owner or member |
| GET | `/api/warehouses/{id}` | Authenticated owner or member |
| PUT | `/api/warehouses/{id}` | Authenticated owner or member |
| PATCH | `/api/warehouses/{id}/status` | Authenticated owner or member. Body status is `ACTIVE` or `INACTIVE`. |
| GET | `/api/warehouses/{warehouseId}/mappings` | Authenticated owner or member |
| POST | `/api/warehouses/{warehouseId}/mappings` | Authenticated owner or member |
| PUT | `/api/warehouse-mappings/{id}` | Authenticated owner or member |
| DELETE | `/api/warehouse-mappings/{id}` | Authenticated owner or member. Removes the mapping record. |

Unauthenticated requests return 401. A warehouse, mapping, or channel connection that belongs to another tenant returns 404. List responses include `mappingCount` for each warehouse.

## Testing

- Backend unit tests cover token creation, password rules, slug suffixing, channel creation, updates, status rules, validation, duplicate marketplace accounts, product and SKU validation, seller SKU uniqueness, product update and archive, mapping creation, duplicate external SKUs, invalid mapping relationships, warehouse creation and updates, duplicate warehouse codes, warehouse status changes, warehouse mapping creation, duplicate external warehouse ids, and cross-tenant mapping validation.
- Spring Boot tests with Testcontainers MySQL apply Flyway on a clean database. They cover identity flows, channel isolation, product catalog isolation, and warehouse isolation, including owner and member warehouse creation, shared codes across tenants, status changes, mapping ownership, multiple mappings, duplicate external warehouse ids, and cross-tenant access.
- Frontend Vitest tests cover the auth guard, login form validation, channel and product flows, warehouse listing with search and status filters, warehouse form validation and editing, warehouse status confirmation, warehouse mapping creation and editing, duplicate mapping errors, and empty or loading states.
- Docker must be running for the backend integration test.

## Not in this application yet

Order ingest, batches, tag loops, packing, documents, manifests, inventory, stock quantities, stock adjustments, reservations, marketplace adapters, OAuth, credential storage, product publication, and order or inventory synchronization are not implemented. Those capabilities should follow the module boundaries in the architecture decision document when they are implemented.
