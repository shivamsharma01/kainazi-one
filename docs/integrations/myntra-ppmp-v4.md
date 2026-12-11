# Myntra PPMP V4 integration

Backend integration for Myntra's Partner Platform (PPMP V4), built on the shared marketplace foundation
(`com.kainazi.one.marketplace`). Code lives in `com.kainazi.one.marketplace.myntra`; HTTP routes are under
`/api/marketplace/myntra`. The machine-readable form of the matrix below is `GET /api/marketplace/myntra/contract`
(`MyntraContract`).

Scope: PPMP V4 only. OMNI and IJIT are not implemented.

## 1. What is verified and what is not

The source is the Mockify contract workbook (`docs/Mockify Contracts-2 (2) (1) (4) (8).xlsx`).

* **Request structures** of the populated rows are implemented exactly (headers, paths, JSON bodies).
* **Response schemas are almost all blank.** No response field is treated as verified. Responses are parsed as
  schema-agnostic `JsonNode` and returned raw to the caller. The only response facts taken from the workbook are the
  comments on *Create mock order*: `sellerOrderId` and `partnerResponse` exist (their nesting is unverified, so the
  integration searches a few levels deep for `sellerOrderId`).
* **Token parsing is unverified.** The token responses are blank. `MyntraTokenParser` best-effort extracts
  `access_token` | `accessToken` | `token`, `refresh_token` | `refreshToken` and `expires_in` | `expiresIn` from the root
  object or a direct child object. If no access token is found the call fails with `MYNTRA_AUTH_FAILED` and states that
  the parse is unverified. When the real schema is confirmed, only `MyntraTokenParser` needs to change.
* **Callback (webhook) event schemas are missing.** Callbacks are captured raw and durably; nothing is parsed into
  orders, returns or inventory. Order mapping is **blocked** until Myntra supplies the schemas
  (`MYNTRA_MAPPING_BLOCKED`, HTTP 501, for adapter `fetchOrders` / `fetchOrderDetail`).
* **Assignment Update** is "Not available currently" in the workbook. It is exposed as an unavailable capability
  (HTTP 501 `MYNTRA_CAPABILITY_UNAVAILABLE`) and never calls Myntra.

### Environments

| Environment | Base URL | Notes |
|---|---|---|
| Staging (Myntra) | `http://pretrtest-neo.myntapi.com` | Plain HTTP; the default `baseUrl` for `MOCKIFY` connections. |
| Mockify public domain | `https://mockify.myntrainfo.com` | A **different** host. Never substituted for the staging URL. Only used when set explicitly as `mockifyBaseUrl`. |
| Production | none in the workbook | Must be supplied per connection as `productionBaseUrl` (https). |

## 2. Contract matrix

Numbering follows the assignment. Rows 19-24 are the six Mockify post-pack rows present in the workbook; 25 and 26
are unassigned.

Classifications: **CORE** required; **OPTIONAL** implemented, not core; **MOCKIFY_ONLY** simulator, refused for
PRODUCTION; **NOT_AVAILABLE** never called.
Request/response shape: **VERIFIED** structure from a populated sample; **PLACEHOLDER** sample blank/malformed, sent as
supplied; **PARTIAL** comments name some fields; **UNVERIFIED** workbook response blank; **NOT_APPLICABLE**.

| # | API | Myntra call | Class | Request | Response | Our route | Notes |
|---|---|---|---|---|---|---|---|
| 1 | Generate token | `POST /authorization/generate_token` | CORE | VERIFIED | UNVERIFIED | `POST …/connections/{id}/token/generate` | Token fields extracted best-effort (access_token/accessToken/token, refresh_token/refreshToken, expires_in/expiresIn). |
| 2 | Refresh token | `POST /authorization/refresh_token` | CORE | VERIFIED | UNVERIFIED | `POST …/connections/{id}/token/refresh` | Falls back to generate_token when the refresh token is missing or rejected. |
| 3 | Update inventory | `PUT /partner/v4/inventory/update` | CORE | VERIFIED | UNVERIFIED | `POST …/connections/{id}/inventory/update` | Batched to <= 10 SKUs per call. |
| 4 | Update inventory (async) | `PUT /partner/v4/inventory/async/update` | CORE | VERIFIED | UNVERIFIED | `POST …/connections/{id}/inventory/update (async=true)` | Same body and batching as #3. |
| 5 | Failed async inventory acknowledgement | `POST /failureinventory/update` | CORE | PLACEHOLDER | UNVERIFIED | `POST …/connections/{id}/inventory/failure-ack` | Workbook body is {url, headers, method} with blank values. |
| 6 | Search inventory | `POST /partner/v4/inventory/search` | CORE | VERIFIED | UNVERIFIED | `POST …/connections/{id}/inventory/search` | Batched to <= 10 SKUs per call; per-batch bodies returned raw. |
| 7 | Discount override | `PUT /partner/v4/discount/override` | OPTIONAL | VERIFIED | UNVERIFIED | `PUT …/connections/{id}/discount/override` | Optional; implemented, not core. |
| 8 | Update expiry | `PUT /partner/v4/expiry/update` | OPTIONAL | VERIFIED | UNVERIFIED | `PUT …/connections/{id}/expiry/update` | Optional; implemented, not core. |
| 9 | Create mock order | `POST /storefront/v4/mock/order` | MOCKIFY_ONLY | VERIFIED | PARTIAL | `POST …/connections/{id}/simulator/orders` | Header ppmp:true. Comments verify sellerOrderId and partnerResponse exist in the response; nesting is unverified. |
| 10 | Accept order | `PUT /partner/v4/order/{id}/accept` | CORE | VERIFIED | UNVERIFIED | `PUT …/connections/{id}/orders/{sellerOrderId}/accept` | eventTime format yyyy-MM-dd HH:mm:ss; default zone is configurable. |
| 11 | Reject order | `PUT /partner/v4/order/{id}/reject` | CORE | VERIFIED | UNVERIFIED | `PUT …/connections/{id}/orders/{sellerOrderId}/reject` | Workbook sample eventTime '2022-02-09 17:30:0000' looks malformed; value is passed through as supplied. |
| 12 | Ready to dispatch (Myntra or seller invoice) | `PUT /partner/v4/order/readyToDispatch` | CORE | VERIFIED | UNVERIFIED | `PUT …/connections/{id}/orders/ready-to-dispatch` | Variant chosen from the lines: no invoice fields = Myntra invoice; invoice fields + taxEntries = seller invoice. |
| 13 | Ready to ship | `PUT /partner/v4/trackingNumber/{tn}/readyToShip` | CORE | VERIFIED | UNVERIFIED | `PUT …/connections/{id}/tracking-numbers/{trackingNumber}/ready-to-ship` | mocking-partner-name header only for MOCKIFY. |
| 14 | Get order | `GET /partner/v4/order/{id}` | CORE | NOT_APPLICABLE | UNVERIFIED | `GET …/connections/{id}/orders/{sellerOrderId}` | Response schema blank: returned raw, never mapped to an internal order. |
| 15 | Get packet | `GET /partner/v4/packet/{packetId}` | CORE | NOT_APPLICABLE | UNVERIFIED | `GET …/connections/{id}/packets/{packetId}` | Stores a packet reference with a field-name/digest summary only. |
| 16 | Get invoice details | `GET /partner/v4/packet/{packetId}/getInvoiceDetails` | CORE | NOT_APPLICABLE | UNVERIFIED | `GET …/connections/{id}/packets/{packetId}/invoice-details` |  |
| 17 | Download invoice | `GET /partner/v4/packet/{packetId}/getDocument?type=invoice` | CORE | NOT_APPLICABLE | UNVERIFIED | `POST …/connections/{id}/packets/{packetId}/documents/invoice` | Bytes stored via LabelStorage; content type taken from the response header. |
| 18 | Download shipping label | `GET /partner/v4/packet/{packetId}/shippingLabel` | CORE | NOT_APPLICABLE | UNVERIFIED | `POST …/connections/{id}/packets/{packetId}/documents/shipping-label` | Same storage as #17. |
| 19 | Simulate shipped | `PUT /storefront/v4/mock/packet/{packetId}/shipped` | MOCKIFY_ONLY | VERIFIED | UNVERIFIED | `PUT …/connections/{id}/simulator/packets/{packetId}/shipped` | orderLineIds is always []. |
| 20 | Simulate delivered | `PUT /storefront/v4/mock/packet/{packetId}/delivered` | MOCKIFY_ONLY | PLACEHOLDER | UNVERIFIED | `PUT …/connections/{id}/simulator/packets/{packetId}/delivered` | Workbook sample lacks the outer braces; structure taken from #19. orderLineIds is always []. |
| 21 | Simulate lost | `PUT /storefront/v4/mock/packet/{packetId}/lost` | MOCKIFY_ONLY | PLACEHOLDER | UNVERIFIED | `PUT …/connections/{id}/simulator/packets/{packetId}/lost` | Same as #20. |
| 22 | Simulate customer item cancellation | `PUT /storefront/v4/mock/order/{id}/itemCancellation` | MOCKIFY_ONLY | VERIFIED | UNVERIFIED | `PUT …/connections/{id}/simulator/orders/{sellerOrderId}/item-cancellation` | orderLineIds required. |
| 23 | Simulate on hold | `PUT /storefront/v4/mock/order/{id}/onhold` | MOCKIFY_ONLY | PLACEHOLDER | UNVERIFIED | `PUT …/connections/{id}/simulator/orders/{sellerOrderId}/onhold` | Sample lacks outer braces; orderLineIds default []. |
| 24 | Simulate unhold | `PUT /storefront/v4/mock/order/{id}/unhold` | MOCKIFY_ONLY | PLACEHOLDER | UNVERIFIED | `PUT …/connections/{id}/simulator/orders/{sellerOrderId}/unhold` | Workbook body is the flat blank {url, headers, method}; sent as supplied. |
| 27 | Assignment update | `PUT /storefront/v4/mock/order/{id}/assignmentUpdate` | NOT_AVAILABLE | NOT_APPLICABLE | NOT_APPLICABLE | `PUT …/connections/{id}/simulator/orders/{sellerOrderId}/assignment-update` | Workbook: 'Not available currently'. Always answers 501 MYNTRA_CAPABILITY_UNAVAILABLE and never calls Myntra. |
| 28 | Simulate courier return / RTO | `POST /storefront/v4/mock/return/cou_{packetId}` | MOCKIFY_ONLY | PLACEHOLDER | UNVERIFIED | `POST …/connections/{id}/simulator/returns/rto/{packetId}` | Flat blank {url, headers, method} body. |
| 29 | Simulate customer return / RTV | `POST /storefront/v4/mock/return/` | MOCKIFY_ONLY | VERIFIED | UNVERIFIED | `POST …/connections/{id}/simulator/returns/rtv` | Body {endpoint, sellerOrderId, orderLineId}. |
| 30 | RTO update returns | `PUT /storefront/v4/mock/return/cou_{packetId}/update` | MOCKIFY_ONLY | PLACEHOLDER | UNVERIFIED | `PUT …/connections/{id}/simulator/returns/rto/{packetId}/update` | Flat blank body. |
| 31 | RTV update returns | `PUT /storefront/v4/mock/return/cus_{returnId}/update` | MOCKIFY_ONLY | PLACEHOLDER | UNVERIFIED | `PUT …/connections/{id}/simulator/returns/rtv/{returnId}/update` | Flat blank body. |
| 32 | Seller cancel items | `PUT /partner/v4/order/{id}/cancelItems` | CORE | VERIFIED | UNVERIFIED | `PUT …/connections/{id}/orders/{sellerOrderId}/cancel-items` |  |
| 33 | Add/update SKU | `PUT /sku` | CORE | VERIFIED | UNVERIFIED | `PUT …/connections/{id}/catalog/skus` |  |
| 34 | Add/update warehouse | `PUT /warehouse` | CORE | VERIFIED | UNVERIFIED | `PUT …/connections/{id}/catalog/warehouses` | |

## 3. Credentials

Stored as JSON, encrypted with the existing shipping `CredentialCipher` in `channel_connections` (via
`MarketplaceCredentialService`; no second encryption path). Saved with
`PUT /api/marketplace/myntra/connections/{id}/credentials` (OWNER only). `GET` returns a masked view only: secrets and
tokens are never returned. Omitted fields keep their stored value, so the secret key need not be re-sent. Changing
credentials discards cached tokens.

| Field | Meaning |
|---|---|
| `merchantId` | Sent as `merchant_id` for token calls. |
| `secretKey` | Sent as the `secret_key` header on token generation. |
| `environment` | `MOCKIFY` (default) or `PRODUCTION`. |
| `baseUrl` | MOCKIFY: partner API host, defaults to the staging URL. |
| `mockifyBaseUrl` | MOCKIFY only. Host for `/storefront/...` simulator calls; falls back to `baseUrl`. |
| `productionBaseUrl` / `productionBaseUrlConfigured` | PRODUCTION target. See rules below. |
| `partnerStore` | `x-partner-store` header (default `Myntra`). |
| `mockingPartnerName` | `mocking-partner-name` header value (MOCKIFY only). |
| `accessToken`, `refreshToken`, `tokenExpiresAt` | Written by the integration, never by the caller. |
| `callbackApiKey` | Expected `x-api-key` on callbacks. |
| `inventoryAvailableMode` | `ON_HAND_MINUS_RESERVED` (default) or `ON_HAND`, used when an inventory quantity is derived. |
| `processingSlaDefault` | Default `processingSla` when an item has none (default `kainazi.myntra.default-processing-sla`). |

### Environment rules

* `mocking-partner-name` is sent **only** when `environment=MOCKIFY` and a name is set, and only on the calls where the
  workbook shows it (token generation, readyToShip, GET order/packet/invoiceDetails, document downloads).
* `ppmp: true` is sent only on *Create mock order*.
* `PRODUCTION`:
  * every simulator/mock endpoint (#9, #19-#31) is refused with 403 `SIMULATOR_NOT_ALLOWED_IN_PRODUCTION`
    before any network call or token use;
  * the target must be `productionBaseUrl` (https), or `baseUrl` together with `productionBaseUrlConfigured=true`;
  * `http://` URLs, the staging host (`pretrtest`) and the Mockify host are refused;
  * otherwise saving or using the connection fails with 409 `PRODUCTION_CONFIGURATION_REQUIRED`. Nothing is stored
    when validation fails.
* Optional hardening: `kainazi.myntra.allowed-base-url-hosts` (comma separated) restricts every target host.
  HTTP redirects are never followed; error messages never contain URLs, headers or secrets.

## 4. Behaviour

* **Rate limit**: sliding window per connection, `kainazi.myntra.rate-limit-per-minute` (default 100). Calls wait up to
  `rate-limit-max-wait` and then fail with 429 `MYNTRA_RATE_LIMITED`.
* **Batching**: inventory update/async update/search are split into batches of at most 10 SKUs (hard cap; the
  configured `inventory-batch-size` can only lower it). Batches run in order and stop at the first failure
  (`batch n/m` in the error). Responses are returned per batch.
* **Inventory quantity**: when an item has no `quantity` it is derived from internal stock through the existing
  channel SKU/warehouse mappings (`ProductService.resolveSkuIdByExternal`,
  `WarehouseService.resolveWarehouseIdByExternal`) and `inventoryAvailableMode`; negative values are clamped to 0.
* **Tokens**: generated on demand. A per-connection monitor serialises generate/refresh, re-reads the committed
  credentials inside the lock, and persists rotated tokens (encrypted) in a separate `REQUIRES_NEW` transaction.
  A 401 triggers one refresh (falling back to generate) and one retry. Concurrent callers share one refresh.
* **Sync tracking**: every mutating call is a `MarketplaceSyncService` operation (new types `CATALOG_SYNC`,
  `ORDER_CANCELLATION`, `DOCUMENT_FETCH`, `SIMULATOR_ACTION`, plus existing ones) with attempts and an idempotency key.
  Client-supplied `idempotencyKey` values are hashed. Order-lifecycle and catalog calls are replay-safe by
  default (deterministic key from the body); inventory and simulator calls are re-executable unless a key is given.
  Failed calls leave a `FAILED` row.
* **Packets and documents**: `myntra_packet_refs` keeps `packet_id`, `tracking_number`, `status` and a `raw_summary`
  holding only field names and a SHA-256 of the response (no customer data). Invoices and labels are stored through
  `LabelStorage` (`myntra_documents`), served with `nosniff`, `attachment` and a restricted content type.
* **Linking orders**: no order is created from Myntra data. `myntra_order_links` is filled explicitly, either with
  `POST .../orders/{sellerOrderId}/link` or by passing `internalOrderId` when creating a mock order. The internal order
  must belong to the same connection (create it with `POST /api/orders` or `OrderService.createChannelImport` once the
  order schema is known).

## 5. Callbacks

`POST /api/marketplace/myntra/callbacks/{connectionId}` is public (no JWT) and authenticated by the `x-api-key` header
compared with the connection's `callbackApiKey` (constant time). Rules:

* unknown, non-Myntra, inactive connection or bad key: uniform 401 (no existence leak); authentication happens before
  the body is read;
* an unset key is accepted for `MOCKIFY` connections only, never for `PRODUCTION`;
* body limit `kainazi.myntra.max-callback-bytes` (default 1 MB, 413 above it);
* the payload is stored RAW (`marketplace_inbound_events` with type `MYNTRA_CALLBACK_RAW`, status `RECEIVED`, plus the
  full body in `myntra_callback_payloads`). No parsing, no order creation, no replay (409). The tenant is taken from
  the connection. Owners read the full body with `GET /api/marketplace/myntra/callbacks/{eventId}/raw`.

## 6. Data model (V11)

* `myntra_order_links` (tenant, connection, order, `seller_order_id`; unique per connection on both ids)
* `myntra_packet_refs` (tenant, connection, nullable order, `packet_id`, `tracking_number`, `status`, `raw_summary`)
* `myntra_documents` (tenant, connection, `packet_id`, `doc_type`, `storage_key`, `content_type`, `byte_size`, `checksum`, `created_at`)
* `myntra_callback_payloads` (raw body per captured event)
* the sync operation CHECK constraint is extended with the four new operation types.

These are Myntra-specific reference tables only; business data stays in `orders`, `channel_connections` and friends.

## 7. Configuration

`application.yml`, prefix `kainazi.myntra`: `connect-timeout`, `read-timeout`, `rate-limit-per-minute`,
`rate-limit-max-wait`, `inventory-batch-size`, `token-refresh-skew`, `default-processing-sla`, `staging-base-url`,
`event-time-zone`, `max-response-bytes`, `max-callback-bytes`, `allowed-base-url-hosts`. Per-connection secrets are
never read from configuration or `.env`; see `.env.example`.

## 8. Assumptions and open gaps

* `event-time-zone` (default `Asia/Kolkata`) and `default-processing-sla` (default 3) are assumptions; the workbook
  gives only the `yyyy-MM-dd HH:mm:ss` format and sample values.
* The workbook reject sample `eventTime` (`2022-02-09 17:30:0000`) looks malformed; supplied values are passed through
  unchanged.
* Rows #5, #20, #21, #23, #24, #28, #30, #31 have blank or incomplete sample bodies (flat `{url, headers, method}` or
  missing braces). They are sent as supplied; their real shape needs confirming with Myntra.
* The mock-order `sellerOrderId` is searched up to three levels deep because its position is only described in a comment.
* The Mockify host is separate from the staging host. Without an explicit `mockifyBaseUrl`, simulator calls use
  `baseUrl`.
* Blocked until Myntra provides schemas: callback event parsing, order import from Myntra order/packet responses,
  return/RTO/RTV mapping, shipment status synchronisation. The generic adapter therefore advertises only
  `AUTHENTICATE`, `REFRESH_CREDENTIALS`, `PUSH_INVENTORY` and `WEBHOOK_EVENTS`.

## 9. Implementation notes

* `MarketplaceSyncService.complete` uses `noRollbackFor = RuntimeException` so the `FAILED` audit row survives when it is
  the outermost transaction (the Myntra operations service is deliberately non-transactional so HTTP calls never hold a
  DB transaction).
* `ChannelConnection` is `@DynamicUpdate` and exposes `rotateCredentials(...)`, so a stale managed copy (for example in the
  generic `/inventory/push` transaction) cannot overwrite tokens rotated in the separate transaction.
* `MarketplaceCredentialEnricher` injects `connectionId`/`tenantId` into the decrypted credentials in memory only; this lets
  the generic `MarketplaceAdapter` methods persist rotated tokens without changing the adapter interface.
* Secrets and tokens are never logged; `toString` of credentials and requests is masked.

## 10. Frontend

Angular routes (auth-guarded):

* `/marketplace/myntra` — tenant MYNTRA channel connection picker
* `/marketplace/myntra/:connectionId` — configuration, dashboard, inventory, orders/packets, and a MOCKIFY-only
  Mockify testing console

Credentials are edited by OWNER only; secrets use password inputs and never echo back. The Mockify console is hidden
and blocked when the connection environment is `PRODUCTION`. Navigation links appear under Marketplace.

## 11. Tests

`./mvnw -Dtest='Myntra*' test` runs the unit tests (request construction, environment headers, batching, rate limit,
production restrictions, credential masking, token manager concurrency) and `MyntraMarketplaceFlowTest`
(Testcontainers MySQL plus a JDK `HttpServer` standing in for Myntra: tokens, inventory, mock order, RTD variants,
documents, callbacks, simulator blocked in PRODUCTION, tenant isolation).

Frontend: `npm test -- --watch=false` covers connection list filtering, credential masking, auth operations, inventory
submit, order/packet views, Mockify visibility restrictions, and route protection. `npm run build` must succeed.
