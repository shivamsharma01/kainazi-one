package com.kainazi.one.marketplace.myntra;

import com.kainazi.one.channel.ChannelAuthType;
import com.kainazi.one.channel.ChannelConnection;
import com.kainazi.one.channel.ChannelConnectionService;
import com.kainazi.one.channel.ChannelDtos;
import com.kainazi.one.channel.ChannelSyncHealth;
import com.kainazi.one.channel.ChannelType;
import com.kainazi.one.inventory.InventoryBalance;
import com.kainazi.one.inventory.InventoryBalanceRepository;
import com.kainazi.one.marketplace.MarketplaceCredentialService;
import com.kainazi.one.marketplace.MarketplaceDtos;
import com.kainazi.one.marketplace.MarketplaceSyncOperation;
import com.kainazi.one.marketplace.MarketplaceSyncService;
import com.kainazi.one.marketplace.SyncDirection;
import com.kainazi.one.marketplace.SyncOperationType;
import com.kainazi.one.marketplace.SyncStatus;
import com.kainazi.one.marketplace.SyncStatusApi;
import com.kainazi.one.marketplace.myntra.MyntraDtos.AcceptOrderRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.CallResult;
import com.kainazi.one.marketplace.myntra.MyntraDtos.CancelItemsRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.DiscountOverrideRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.Endpoint;
import com.kainazi.one.marketplace.myntra.MyntraDtos.ExpiryUpdateRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.InventoryItem;
import com.kainazi.one.marketplace.myntra.MyntraDtos.InventoryUpdateRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.MockOrderRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.ReadyToDispatchRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.RejectOrderRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.ReturnSimulatorRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.SimulatorFlatRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.SkuPriceRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.UpsertCredentialsRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.WarehouseSkusRequest;
import com.kainazi.one.order.OrderDtos;
import com.kainazi.one.order.OrderService;
import com.kainazi.one.product.ProductService;
import com.kainazi.one.shipping.storage.LabelStorage;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.warehouse.WarehouseService;
import com.kainazi.one.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Orchestrates Myntra operations over the shared marketplace foundation: ownership/ACTIVE checks via
 * {@link ChannelConnectionService}, decrypted credentials via {@link MarketplaceCredentialService}, and
 * idempotent, auditable execution via {@link MarketplaceSyncService}.
 *
 * <p>Deliberately NOT {@code @Transactional}: the HTTP calls must not hold a DB transaction, and sync failure
 * rows must commit even though the exception is rethrown.
 */
@Service
public class MyntraOperationsService {

    private static final int RAW_TEXT_LIMIT = 2000;

    private final ChannelConnectionService channels;
    private final MarketplaceCredentialService credentials;
    private final MarketplaceSyncService syncs;
    private final MyntraClient client;
    private final MyntraConnectionSupport support;
    private final MyntraProperties properties;
    private final ObjectMapper mapper;
    private final OrderService orders;
    private final ProductService products;
    private final WarehouseService warehouses;
    private final InventoryBalanceRepository balances;
    private final MyntraOrderLinkRepository links;
    private final MyntraPacketRefRepository packets;
    private final MyntraDocumentRepository documents;
    private final LabelStorage storage;

    public MyntraOperationsService(
            ChannelConnectionService channels,
            MarketplaceCredentialService credentials,
            MarketplaceSyncService syncs,
            MyntraClient client,
            MyntraConnectionSupport support,
            MyntraProperties properties,
            ObjectMapper mapper,
            OrderService orders,
            ProductService products,
            WarehouseService warehouses,
            InventoryBalanceRepository balances,
            MyntraOrderLinkRepository links,
            MyntraPacketRefRepository packets,
            MyntraDocumentRepository documents,
            LabelStorage storage) {
        this.channels = channels;
        this.credentials = credentials;
        this.syncs = syncs;
        this.client = client;
        this.support = support;
        this.properties = properties;
        this.mapper = mapper;
        this.orders = orders;
        this.products = products;
        this.warehouses = warehouses;
        this.balances = balances;
        this.links = links;
        this.packets = packets;
        this.documents = documents;
        this.storage = storage;
    }

    // =====================================================================================================
    // credentials & tokens
    // =====================================================================================================

    public MyntraCredentials.MaskedView getCredentials(UUID connectionId) {
        ChannelConnection connection = requireMyntra(channels.requireOwnedEntity(connectionId));
        if (!connection.isCredentialsConfigured()) {
            throw new ApiException(404, "Myntra credentials are not configured for this connection");
        }
        return MyntraCredentials.parse(mapper, credentials.decryptCredentials(connection)).masked();
    }

    /**
     * Tenant-scoped environment visibility without secrets. Available to OWNER and MEMBER so the UI
     * never has to infer MOCKIFY from missing OWNER credential access (Astra A-10).
     */
    public IntegrationStatusView integrationStatus(UUID connectionId) {
        ChannelConnection connection = requireMyntra(channels.requireOwnedEntity(connectionId));
        if (!connection.isCredentialsConfigured()) {
            return new IntegrationStatusView(false, null, false);
        }
        MyntraCredentials parsed = MyntraCredentials.parse(mapper, credentials.decryptCredentials(connection));
        return new IntegrationStatusView(
                true, parsed.environment(), parsed.environment() == MyntraEnvironment.PRODUCTION);
    }

    public record IntegrationStatusView(
            boolean credentialsConfigured, MyntraEnvironment environment, boolean production) {
    }

    public ChannelDtos.ChannelResponse upsertCredentials(UUID connectionId, UpsertCredentialsRequest request) {
        ChannelConnection connection = requireMyntra(channels.requireOwnedEntity(connectionId));
        MyntraCredentials existing = connection.isCredentialsConfigured()
                ? MyntraCredentials.parse(mapper, credentials.decryptCredentials(connection))
                : null;
        MyntraEnvironment environment = request.environment() != null
                ? request.environment()
                : existing != null ? existing.environment() : MyntraEnvironment.MOCKIFY;
        MyntraCredentials merged = new MyntraCredentials(
                null,
                null,
                request.merchantId().trim(),
                firstNonBlank(request.secretKey(), existing == null ? null : existing.secretKey()),
                environment,
                firstNonBlank(request.baseUrl(), existing == null ? null : existing.baseUrl()),
                firstNonBlank(request.mockifyBaseUrl(), existing == null ? null : existing.mockifyBaseUrl()),
                firstNonBlank(request.productionBaseUrl(), existing == null ? null : existing.productionBaseUrl()),
                request.productionBaseUrlConfigured() != null
                        ? request.productionBaseUrlConfigured()
                        : existing != null && existing.productionBaseUrlConfigured(),
                firstNonBlank(request.partnerStore(), existing == null ? null : existing.partnerStore()),
                firstNonBlank(request.mockingPartnerName(), existing == null ? null : existing.mockingPartnerName()),
                null,
                null,
                null,
                firstNonBlank(request.callbackApiKey(), existing == null ? null : existing.callbackApiKey()),
                request.inventoryAvailableMode() != null
                        ? request.inventoryAvailableMode()
                        : existing != null ? existing.inventoryAvailableMode() : InventoryAvailableMode.ON_HAND_MINUS_RESERVED,
                request.processingSlaDefault() != null
                        ? request.processingSlaDefault()
                        : existing == null ? null : existing.processingSlaDefault());
        if (merged.processingSlaDefault() != null && merged.processingSlaDefault() < 0) {
            throw MyntraException.invalid("processingSlaDefault must be zero or greater");
        }
        // Fail fast on unusable configuration (PRODUCTION_CONFIGURATION_REQUIRED, bad URLs).
        merged.resolveBaseUri(properties);
        if (merged.mockifyBaseUrl() != null && !merged.isProduction()) {
            merged.resolveSimulatorUri(properties);
        }
        String json = merged.toStoredJson(mapper).toString();
        return credentials.upsertCredentials(
                connectionId,
                new MarketplaceDtos.UpsertCredentialsRequest(
                        ChannelAuthType.OAUTH2, json, null, MyntraMarketplaceAdapter.INTEGRATION_VERSION));
    }

    /** Generates a fresh token (partner key) and persists it encrypted. */
    public ChannelDtos.ChannelResponse generateToken(UUID connectionId) {
        return credentials.authenticate(connectionId);
    }

    /** Refreshes the token via refresh_token (fallback: generate), tracked as an AUTH_REFRESH sync. */
    public CallResult refreshToken(UUID connectionId) {
        Ctx ctx = context(connectionId);
        String key = "myntra:auth-refresh:" + connectionId + ":" + UUID.randomUUID();
        MarketplaceSyncOperation op = beginOp(ctx, SyncOperationType.AUTH_REFRESH, key);
        try {
            MyntraTokenManager.TokenResult result = syncs.complete(
                    op,
                    attempt -> {
                        MyntraTokenManager.TokenResult token = client.refresh(ctx.creds());
                        if (!token.success()) {
                            throw new MyntraException(
                                    502,
                                    token.errorCode() == null ? MyntraException.AUTH_FAILED : token.errorCode(),
                                    "Token refresh failed");
                        }
                        return token;
                    },
                    token -> "Myntra token refreshed");
            support.markAuth(ctx.tenantId(), connectionId, true, result.expiresAt());
            return new CallResult(
                    op.getId(),
                    SyncStatusApi.toApi(SyncStatus.SUCCEEDED),
                    null,
                    null,
                    null,
                    List.of("Token response schema is unverified in the workbook; extraction is best effort"));
        } catch (RuntimeException ex) {
            support.markAuth(ctx.tenantId(), connectionId, false, null);
            throw ex;
        }
    }

    // =====================================================================================================
    // inventory & catalog
    // =====================================================================================================

    public CallResult updateInventory(UUID connectionId, InventoryUpdateRequest request) {
        Ctx ctx = context(connectionId);
        List<InventoryItem> items = resolveInventoryItems(ctx, request.items());
        String op = Boolean.TRUE.equals(request.async()) ? "inventory/async/update" : "inventory/update";
        String key = idempotencyKey(connectionId, "inventory", request.idempotencyKey(), null);
        return run(ctx, SyncOperationType.INVENTORY_SYNC, op, key, false, creds -> client.updateInventory(creds, items, Boolean.TRUE.equals(request.async())), null)
                .result();
    }

    public CallResult failureInventoryAck(UUID connectionId, Endpoint endpoint, String idempotencyKey) {
        Ctx ctx = context(connectionId);
        String key = idempotencyKey(connectionId, "inventory-failure-ack", idempotencyKey, null);
        return run(ctx, SyncOperationType.INVENTORY_SYNC, "failureinventory/update", key, false,
                        creds -> List.of(client.failureInventory(creds, endpoint)), null)
                .result();
    }

    public CallResult searchInventory(UUID connectionId, List<String> skus) {
        Ctx ctx = context(connectionId);
        return read(ctx, "inventory/search", creds -> client.searchInventory(creds, skus));
    }

    public CallResult discountOverride(UUID connectionId, DiscountOverrideRequest request) {
        Ctx ctx = context(connectionId);
        String key = idempotencyKey(connectionId, "discount", request.idempotencyKey(), request);
        return run(ctx, SyncOperationType.CATALOG_SYNC, "discount/override", key, false,
                        creds -> List.of(client.discountOverride(creds, request)), null)
                .result();
    }

    public CallResult expiryUpdate(UUID connectionId, ExpiryUpdateRequest request) {
        Ctx ctx = context(connectionId);
        String key = idempotencyKey(connectionId, "expiry", request.idempotencyKey(), request);
        return run(ctx, SyncOperationType.CATALOG_SYNC, "expiry/update", key, false,
                        creds -> List.of(client.expiryUpdate(creds, request)), null)
                .result();
    }

    public CallResult upsertSkus(UUID connectionId, SkuPriceRequest request) {
        Ctx ctx = context(connectionId);
        String key = idempotencyKey(connectionId, "sku", request.idempotencyKey(), request);
        return run(ctx, SyncOperationType.CATALOG_SYNC, "sku", key, false,
                        creds -> List.of(client.upsertSkus(creds, request)), null)
                .result();
    }

    public CallResult upsertWarehouses(UUID connectionId, WarehouseSkusRequest request) {
        Ctx ctx = context(connectionId);
        String key = idempotencyKey(connectionId, "warehouse", request.idempotencyKey(), request);
        return run(ctx, SyncOperationType.CATALOG_SYNC, "warehouse", key, false,
                        creds -> List.of(client.upsertWarehouses(creds, request)), null)
                .result();
    }

    private List<InventoryItem> resolveInventoryItems(Ctx ctx, List<InventoryItem> requested) {
        Set<String> seen = new HashSet<>();
        List<InventoryItem> resolved = new ArrayList<>();
        UUID tenantId = ctx.tenantId();
        for (InventoryItem item : requested) {
            if (!seen.add(item.storeCode() + "\u0000" + item.sku())) {
                throw MyntraException.invalid("Duplicate sku/storeCode pair: " + item.sku() + "/" + item.storeCode());
            }
            Integer quantity = item.quantity();
            if (quantity == null) {
                // Derive from internal stock through the channel SKU/warehouse mappings.
                UUID skuId = products.resolveSkuIdByExternal(ctx.connection().getId(), item.sku());
                UUID warehouseId = warehouses.resolveWarehouseIdByExternal(ctx.connection().getId(), item.storeCode());
                Optional<InventoryBalance> balance = balances.findByTenantIdAndSkuIdAndWarehouseId(tenantId, skuId, warehouseId);
                quantity = ctx.creds().inventoryAvailableMode().compute(
                        balance.map(InventoryBalance::getOnHandQuantity).orElse(0),
                        balance.map(InventoryBalance::getReservedQuantity).orElse(0));
            } else if (quantity < 0) {
                throw MyntraException.invalid("quantity must be zero or greater for SKU " + item.sku());
            }
            resolved.add(new InventoryItem(item.sku(), item.storeCode(), quantity, item.processingSla()));
        }
        return resolved;
    }

    // =====================================================================================================
    // order lifecycle
    // =====================================================================================================

    public CallResult acceptOrder(UUID connectionId, String sellerOrderId, AcceptOrderRequest request) {
        Ctx ctx = context(connectionId);
        String key = idempotencyKey(connectionId, "accept:" + sellerOrderId, null, request);
        // External accept must succeed and be recorded before any internal confirm.
        CallResult result = run(
                        ctx,
                        SyncOperationType.ORDER_ACKNOWLEDGEMENT,
                        "order/accept",
                        key,
                        false,
                        creds -> List.of(client.acceptOrder(creds, sellerOrderId, request)),
                        null)
                .result();
        applyLinkedAccept(ctx, sellerOrderId);
        return result;
    }

    public CallResult rejectOrder(UUID connectionId, String sellerOrderId, RejectOrderRequest request) {
        Ctx ctx = context(connectionId);
        String key = idempotencyKey(connectionId, "reject:" + sellerOrderId, null, request);
        CallResult result = run(
                        ctx,
                        SyncOperationType.ORDER_ACKNOWLEDGEMENT,
                        "order/reject",
                        key,
                        false,
                        creds -> List.of(client.rejectOrder(creds, sellerOrderId, request)),
                        null)
                .result();
        applyLinkedReject(ctx, sellerOrderId);
        return result;
    }

    /**
     * RTD request/response contract is verified for PPMP HTTP, but PPMP may skip accept and call RTD
     * directly. No automatic internal order status transition is applied here — sellers manage
     * confirm/processing separately unless an explicit product rule is later verified.
     */
    public CallResult readyToDispatch(UUID connectionId, ReadyToDispatchRequest request) {
        Ctx ctx = context(connectionId);
        String key = idempotencyKey(connectionId, "rtd", null, request);
        return run(ctx, SyncOperationType.FULFILLMENT_SYNC, "order/readyToDispatch", key, false,
                        creds -> List.of(client.readyToDispatch(creds, request)), null)
                .result();
    }

    private void applyLinkedAccept(Ctx ctx, String sellerOrderId) {
        links.findByTenantIdAndChannelConnectionIdAndSellerOrderId(
                        ctx.tenantId(), ctx.connection().getId(), sellerOrderId)
                .ifPresent(link -> {
                    OrderDtos.OrderResponse order = orders.get(link.getOrderId());
                    if (order.status() == com.kainazi.one.order.OrderStatus.ON_HOLD) {
                        orders.releaseHold(link.getOrderId(), new OrderDtos.TransitionRequest("Myntra accept"));
                        order = orders.get(link.getOrderId());
                    }
                    if (order.status() == com.kainazi.one.order.OrderStatus.NEW) {
                        orders.confirm(
                                link.getOrderId(),
                                new OrderDtos.TransitionRequest("Myntra accept succeeded"));
                    }
                });
    }

    private void applyLinkedReject(Ctx ctx, String sellerOrderId) {
        links.findByTenantIdAndChannelConnectionIdAndSellerOrderId(
                        ctx.tenantId(), ctx.connection().getId(), sellerOrderId)
                .ifPresent(link -> {
                    OrderDtos.OrderResponse order = orders.get(link.getOrderId());
                    if (order.status() != com.kainazi.one.order.OrderStatus.CANCELLED) {
                        try {
                            orders.cancel(
                                    link.getOrderId(),
                                    new OrderDtos.CancelRequest("Myntra reject succeeded"));
                        } catch (ApiException ex) {
                            // Leave external reject SUCCESS; surface ambiguity for ops if cancel blocked.
                            if (ex.getStatus() == 409) {
                                throw new ApiException(
                                        409,
                                        "Myntra reject succeeded but internal order cannot be cancelled: "
                                                + ex.getMessage());
                            }
                            throw ex;
                        }
                    }
                });
    }

    public CallResult readyToShip(UUID connectionId, String trackingNumber) {
        Ctx ctx = context(connectionId);
        String key = idempotencyKey(connectionId, "rts:" + trackingNumber, null, null);
        return run(ctx, SyncOperationType.SHIPMENT_SYNC, "trackingNumber/readyToShip", key, false,
                        creds -> List.of(client.readyToShip(creds, trackingNumber)),
                        (creds, responses) -> packets
                                .findFirstByTenantIdAndChannelConnectionIdAndTrackingNumber(
                                        ctx.tenantId(), connectionId, trackingNumber)
                                .ifPresent(packet -> {
                                    packet.advance(MyntraPacketStatus.READY_TO_SHIP, null, Instant.now());
                                    packets.save(packet);
                                }))
                .result();
    }

    public CallResult cancelItems(UUID connectionId, String sellerOrderId, CancelItemsRequest request) {
        Ctx ctx = context(connectionId);
        String key = idempotencyKey(connectionId, "cancel:" + sellerOrderId, null, request);
        return run(ctx, SyncOperationType.ORDER_CANCELLATION, "order/cancelItems", key, false,
                        creds -> List.of(client.cancelItems(creds, sellerOrderId, request)), null)
                .result();
    }

    public CallResult assignmentUpdate(UUID connectionId) {
        context(connectionId);
        throw new MyntraException(
                501,
                MyntraException.CAPABILITY_UNAVAILABLE,
                "Assignment Update is marked 'Not available currently' in the Myntra workbook and is not called");
    }

    // =====================================================================================================
    // reads, packets, documents
    // =====================================================================================================

    public CallResult getOrder(UUID connectionId, String sellerOrderId) {
        Ctx ctx = context(connectionId);
        return read(ctx, "order/get", creds -> List.of(client.getOrder(creds, sellerOrderId)));
    }

    public CallResult getPacket(UUID connectionId, String packetId) {
        Ctx ctx = context(connectionId);
        CallResult result = read(ctx, "packet/get", creds -> List.of(client.getPacket(creds, packetId)));
        MyntraPacketRef ref = packetRef(ctx, packetId);
        ref.advance(MyntraPacketStatus.FETCHED, summarize(result.body()), Instant.now());
        packets.save(ref);
        return result;
    }

    public CallResult getInvoiceDetails(UUID connectionId, String packetId) {
        Ctx ctx = context(connectionId);
        return read(ctx, "packet/getInvoiceDetails", creds -> List.of(client.getInvoiceDetails(creds, packetId)));
    }

    public MyntraDtos.DocumentFetchResponse fetchDocument(UUID connectionId, String packetId, MyntraDocumentType type) {
        Ctx ctx = context(connectionId);
        String op = type == MyntraDocumentType.INVOICE ? "packet/getDocument?type=invoice" : "packet/shippingLabel";
        String key = "myntra:document:" + connectionId + ":" + UUID.randomUUID();
        AtomicReference<MyntraDocument> stored = new AtomicReference<>();
        Outcome outcome = run(ctx, SyncOperationType.DOCUMENT_FETCH, op, key, false,
                creds -> List.of(type == MyntraDocumentType.INVOICE
                        ? client.downloadInvoice(creds, packetId)
                        : client.downloadShippingLabel(creds, packetId)),
                (creds, responses) -> {
                    MyntraResponse response = responses.get(0);
                    if (response.body() == null || response.body().length == 0) {
                        throw new MyntraException(502, MyntraException.UPSTREAM_ERROR, op + " returned an empty body");
                    }
                    UUID id = UUID.randomUUID();
                    String contentType = normalizeContentType(response.contentType());
                    String storageKey = "myntra-" + id + extension(contentType);
                    storage.store(ctx.tenantId(), storageKey, response.body());
                    MyntraDocument doc = documents.save(new MyntraDocument(
                            id, ctx.tenantId(), connectionId, packetId, type, storageKey, contentType,
                            response.body().length, sha256(response.body()), Instant.now()));
                    stored.set(doc);
                    MyntraPacketRef ref = packetRef(ctx, packetId);
                    ref.advance(MyntraPacketStatus.DOCUMENTS_FETCHED, null, Instant.now());
                    packets.save(ref);
                });
        // Never return the document bytes inline; they are retrievable through the document endpoint.
        CallResult call = new CallResult(
                outcome.result().syncOperationId(),
                outcome.result().syncStatus(),
                outcome.result().httpStatus(),
                null,
                null,
                outcome.result().notes());
        return new MyntraDtos.DocumentFetchResponse(call, stored.get() == null ? null : toResponse(stored.get()));
    }

    public List<MyntraDtos.DocumentResponse> listDocuments(UUID connectionId, String packetId) {
        channels.requireOwnedEntity(connectionId);
        return documents
                .findByTenantIdAndChannelConnectionIdAndPacketIdOrderByCreatedAtDesc(
                        TenantContext.tenantId(), connectionId, packetId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public record DocumentContent(MyntraDtos.DocumentResponse meta, byte[] bytes) {
    }

    public DocumentContent loadDocument(UUID documentId) {
        UUID tenantId = TenantContext.tenantId();
        MyntraDocument doc = documents
                .findByIdAndTenantId(documentId, tenantId)
                .orElseThrow(() -> new ApiException(404, "Myntra document not found"));
        return new DocumentContent(toResponse(doc), storage.load(tenantId, doc.getStorageKey()));
    }

    // =====================================================================================================
    // links & packet refs (explicit only; never derived from callbacks)
    // =====================================================================================================

    public MyntraDtos.OrderLinkResponse linkOrder(UUID connectionId, String sellerOrderId, UUID orderId) {
        ChannelConnection connection = requireMyntra(channels.requireOwnedEntity(connectionId));
        return linkOrderInternal(connection.getTenantId(), connectionId, sellerOrderId, orderId);
    }

    private MyntraDtos.OrderLinkResponse linkOrderInternal(
            UUID tenantId, UUID connectionId, String sellerOrderId, UUID orderId) {
        String seller = requireText(sellerOrderId, "sellerOrderId");
        OrderDtos.OrderResponse order = orders.get(orderId); // tenant scoped 404
        if (!connectionId.equals(order.channelConnectionId())) {
            throw new ApiException(422, "Order belongs to a different channel connection");
        }
        Optional<MyntraOrderLink> bySeller =
                links.findByTenantIdAndChannelConnectionIdAndSellerOrderId(tenantId, connectionId, seller);
        if (bySeller.isPresent()) {
            if (bySeller.get().getOrderId().equals(orderId)) {
                return toResponse(bySeller.get());
            }
            throw new ApiException(409, "That Myntra sellerOrderId is already linked to another order");
        }
        if (links.findByTenantIdAndChannelConnectionIdAndOrderId(tenantId, connectionId, orderId).isPresent()) {
            throw new ApiException(409, "That order is already linked to a Myntra sellerOrderId");
        }
        return toResponse(links.save(
                new MyntraOrderLink(UUID.randomUUID(), tenantId, connectionId, orderId, seller, Instant.now())));
    }

    public List<MyntraDtos.OrderLinkResponse> listLinks(UUID connectionId) {
        channels.requireOwnedEntity(connectionId);
        return links.findByTenantIdAndChannelConnectionIdOrderByCreatedAtDesc(TenantContext.tenantId(), connectionId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public MyntraDtos.PacketRefResponse registerPacket(UUID connectionId, MyntraDtos.RegisterPacketRequest request) {
        ChannelConnection connection = requireMyntra(channels.requireOwnedEntity(connectionId));
        if (request.orderId() != null) {
            OrderDtos.OrderResponse order = orders.get(request.orderId());
            if (!connectionId.equals(order.channelConnectionId())) {
                throw new ApiException(422, "Order belongs to a different channel connection");
            }
        }
        Ctx ctx = new Ctx(connection, null);
        MyntraPacketRef ref = packetRef(ctx, request.packetId().trim());
        ref.attach(request.orderId(), request.trackingNumber(), Instant.now());
        return toResponse(packets.save(ref));
    }

    public List<MyntraDtos.PacketRefResponse> listPackets(UUID connectionId) {
        channels.requireOwnedEntity(connectionId);
        return packets.findByTenantIdAndChannelConnectionIdOrderByUpdatedAtDesc(TenantContext.tenantId(), connectionId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private MyntraPacketRef packetRef(Ctx ctx, String packetId) {
        return packets
                .findByTenantIdAndChannelConnectionIdAndPacketId(ctx.tenantId(), ctx.connection().getId(), packetId)
                .orElseGet(() -> packets.save(new MyntraPacketRef(
                        UUID.randomUUID(), ctx.tenantId(), ctx.connection().getId(), null, packetId, null, Instant.now())));
    }

    // =====================================================================================================
    // Mockify simulator (all refused for PRODUCTION connections before any network use)
    // =====================================================================================================

    public CallResult createMockOrder(UUID connectionId, MockOrderRequest request) {
        Ctx ctx = context(connectionId);
        ctx.creds().resolveSimulatorUri(properties);
        if (request.internalOrderId() != null) {
            // Validate the optional link up front so a remote mock order is not created for an unlinkable order.
            OrderDtos.OrderResponse order = orders.get(request.internalOrderId());
            if (!connectionId.equals(order.channelConnectionId())) {
                throw new ApiException(422, "Order belongs to a different channel connection");
            }
        }
        String key = idempotencyKey(connectionId, "mock-order", request.idempotencyKey(), null);
        Outcome outcome = run(ctx, SyncOperationType.SIMULATOR_ACTION, "mock/order", key, true,
                creds -> List.of(client.createMockOrder(creds, request)), null);
        CallResult result = outcome.result();
        List<String> notes = new ArrayList<>(result.notes());
        if (!outcome.responses().isEmpty()) {
            JsonNode body = outcome.responses().get(0).json(mapper);
            // The workbook comments verify that the response carries sellerOrderId and partnerResponse.
            String sellerOrderId = MyntraJson.findText(body, 3, "sellerOrderId");
            if (sellerOrderId == null) {
                notes.add("sellerOrderId not found in the response; its position is documented only as a comment");
            } else {
                notes.add("sellerOrderId=" + sellerOrderId);
                if (request.internalOrderId() != null) {
                    linkOrderInternal(ctx.tenantId(), connectionId, sellerOrderId, request.internalOrderId());
                    notes.add("Linked to internal order " + request.internalOrderId());
                }
            }
        }
        return new CallResult(result.syncOperationId(), result.syncStatus(), result.httpStatus(), result.body(), result.rawText(), notes);
    }

    public CallResult simulatePacketEvent(UUID connectionId, String packetId, String event, MyntraDtos.SimulatorPacketRequest request) {
        Ctx ctx = context(connectionId);
        String key = idempotencyKey(connectionId, "sim-" + event + ":" + packetId, request.idempotencyKey(), null);
        return simulate(ctx, "mock/packet/" + event, key, creds -> client.simulatePacketEvent(creds, packetId, event, request.endpoint()));
    }

    public CallResult simulateItemCancellation(UUID connectionId, String sellerOrderId, MyntraDtos.SimulatorOrderLinesRequest request) {
        Ctx ctx = context(connectionId);
        String key = idempotencyKey(connectionId, "sim-itemcancel:" + sellerOrderId, request.idempotencyKey(), null);
        return simulate(ctx, "mock/order/itemCancellation", key,
                creds -> client.simulateItemCancellation(creds, sellerOrderId, request.endpoint(), request.orderLineIds()));
    }

    public CallResult simulateOnHold(UUID connectionId, String sellerOrderId, MyntraDtos.SimulatorOrderLinesRequest request) {
        Ctx ctx = context(connectionId);
        String key = idempotencyKey(connectionId, "sim-onhold:" + sellerOrderId, request.idempotencyKey(), null);
        return simulate(ctx, "mock/order/onhold", key,
                creds -> client.simulateOnHold(creds, sellerOrderId, request.endpoint(), request.orderLineIds()));
    }

    public CallResult simulateUnhold(UUID connectionId, String sellerOrderId, SimulatorFlatRequest request) {
        Ctx ctx = context(connectionId);
        String key = idempotencyKey(connectionId, "sim-unhold:" + sellerOrderId, request.idempotencyKey(), null);
        return simulate(ctx, "mock/order/unhold", key, creds -> client.simulateUnhold(creds, sellerOrderId, request));
    }

    public CallResult simulateRtoCreate(UUID connectionId, String packetId, SimulatorFlatRequest request) {
        Ctx ctx = context(connectionId);
        String key = idempotencyKey(connectionId, "sim-rto:" + packetId, request.idempotencyKey(), null);
        return simulate(ctx, "mock/return/cou", key, creds -> client.simulateRtoCreate(creds, packetId, request));
    }

    public CallResult simulateRtoUpdate(UUID connectionId, String packetId, SimulatorFlatRequest request) {
        Ctx ctx = context(connectionId);
        String key = idempotencyKey(connectionId, "sim-rto-update:" + packetId, request.idempotencyKey(), null);
        return simulate(ctx, "mock/return/cou/update", key, creds -> client.simulateRtoUpdate(creds, packetId, request));
    }

    public CallResult simulateRtvCreate(UUID connectionId, ReturnSimulatorRequest request) {
        Ctx ctx = context(connectionId);
        String key = idempotencyKey(connectionId, "sim-rtv", request.idempotencyKey(), null);
        return simulate(ctx, "mock/return", key, creds -> client.simulateRtvCreate(creds, request));
    }

    public CallResult simulateRtvUpdate(UUID connectionId, String returnId, SimulatorFlatRequest request) {
        Ctx ctx = context(connectionId);
        String key = idempotencyKey(connectionId, "sim-rtv-update:" + returnId, request.idempotencyKey(), null);
        return simulate(ctx, "mock/return/cus/update", key, creds -> client.simulateRtvUpdate(creds, returnId, request));
    }

    private CallResult simulate(Ctx ctx, String op, String key, Function<MyntraCredentials, MyntraResponse> call) {
        return run(ctx, SyncOperationType.SIMULATOR_ACTION, op, key, true, creds -> List.of(call.apply(creds)), null)
                .result();
    }

    // =====================================================================================================
    // plumbing
    // =====================================================================================================

    private record Ctx(ChannelConnection connection, MyntraCredentials creds) {
        UUID tenantId() {
            return connection.getTenantId();
        }
    }

    private record Outcome(CallResult result, List<MyntraResponse> responses) {
    }

    @FunctionalInterface
    private interface PostProcessor {
        void accept(MyntraCredentials creds, List<MyntraResponse> responses);
    }

    private Ctx context(UUID connectionId) {
        ChannelConnection connection = requireMyntra(channels.requireActiveOwnedEntity(connectionId));
        if (!connection.isCredentialsConfigured()) {
            throw new ApiException(409, "Credentials are not configured for this connection");
        }
        MyntraCredentials parsed = MyntraCredentials.parse(mapper, credentials.decryptCredentials(connection));
        MyntraCredentials creds = parsed.withContext(connection.getId(), connection.getTenantId());
        creds.resolveBaseUri(properties); // PRODUCTION_CONFIGURATION_REQUIRED before anything else
        return new Ctx(connection, creds);
    }

    private ChannelConnection requireMyntra(ChannelConnection connection) {
        if (connection.getChannelType() != ChannelType.MYNTRA) {
            throw new ApiException(400, "Connection is not a Myntra channel");
        }
        return connection;
    }

    private MarketplaceSyncOperation beginOp(Ctx ctx, SyncOperationType type, String key) {
        return syncs.begin(ctx.connection(), type, SyncDirection.OUTBOUND, key, UUID.randomUUID().toString());
    }

    /** Read-only call: no sync row, but the same validation, token handling and rate limiting. */
    private CallResult read(Ctx ctx, String op, Function<MyntraCredentials, List<MyntraResponse>> call) {
        List<MyntraResponse> responses = call.apply(ctx.creds());
        for (MyntraResponse response : responses) {
            client.requireSuccess(response, op, ctx.creds());
        }
        return toCallResult(null, null, responses, List.of());
    }

    private Outcome run(
            Ctx ctx,
            SyncOperationType type,
            String op,
            String key,
            boolean simulator,
            Function<MyntraCredentials, List<MyntraResponse>> call,
            PostProcessor post) {
        if (simulator) {
            ctx.creds().resolveSimulatorUri(properties);
        }
        Optional<MarketplaceSyncOperation> done = syncs.findSucceededByIdempotency(key);
        if (done.isPresent()) {
            return new Outcome(
                    new CallResult(
                            done.get().getId(),
                            SyncStatusApi.toApi(SyncStatus.SUCCEEDED),
                            null,
                            null,
                            null,
                            List.of("Idempotent replay: operation already succeeded; Myntra was not called again")),
                    List.of());
        }
        MarketplaceSyncOperation operation = beginOp(ctx, type, key);
        try {
            List<MyntraResponse> responses = syncs.complete(
                    operation,
                    attempt -> {
                        List<MyntraResponse> result = call.apply(ctx.creds());
                        for (MyntraResponse response : result) {
                            client.requireSuccess(response, op, ctx.creds());
                        }
                        if (post != null) {
                            post.accept(ctx.creds(), result);
                        }
                        return result;
                    },
                    result -> op + " succeeded (HTTP " + result.get(result.size() - 1).statusCode() + ", "
                            + result.size() + " call" + (result.size() == 1 ? "" : "s") + ")");
            support.markSync(ctx.tenantId(), ctx.connection().getId(), ChannelSyncHealth.HEALTHY);
            return new Outcome(toCallResult(operation.getId(), SyncStatus.SUCCEEDED, responses, List.of()), responses);
        } catch (RuntimeException ex) {
            support.markSync(ctx.tenantId(), ctx.connection().getId(), ChannelSyncHealth.FAILING);
            throw ex;
        }
    }

    private CallResult toCallResult(UUID syncId, SyncStatus status, List<MyntraResponse> responses, List<String> notes) {
        String apiStatus = SyncStatusApi.toApi(status);
        if (responses.isEmpty()) {
            return new CallResult(syncId, apiStatus, null, null, null, notes);
        }
        if (responses.size() == 1) {
            MyntraResponse only = responses.get(0);
            JsonNode json = only.json(mapper);
            return new CallResult(syncId, apiStatus, only.statusCode(), json, json == null ? limited(only) : null, notes);
        }
        ArrayNode batches = mapper.createArrayNode();
        int index = 1;
        for (MyntraResponse response : responses) {
            ObjectNode row = batches.addObject();
            row.put("batch", index++);
            row.put("httpStatus", response.statusCode());
            JsonNode json = response.json(mapper);
            if (json != null) {
                row.set("body", json);
            } else {
                row.put("text", limited(response));
            }
        }
        return new CallResult(syncId, apiStatus, responses.get(responses.size() - 1).statusCode(), batches, null, notes);
    }

    private static String limited(MyntraResponse response) {
        String text = response.text();
        return text.length() > RAW_TEXT_LIMIT ? text.substring(0, RAW_TEXT_LIMIT) : text;
    }

    /**
     * Client keys are hashed (bounded length, no cross-connection collisions); otherwise deterministic
     * or random. {@code eventTime} is call metadata, not operation identity (F-54).
     */
    String idempotencyKey(UUID connectionId, String operation, String clientKey, Object bodyForDeterminism) {
        String prefix = "myntra:" + connectionId + ":";
        if (clientKey != null && !clientKey.isBlank()) {
            return prefix + "c:" + sha256(clientKey.trim().getBytes(StandardCharsets.UTF_8));
        }
        // Deterministic keys make order-lifecycle calls (accept/reject/RTD/RTS/cancel/catalog) replay-safe.
        // Simulator and inventory calls without a client key are intentionally re-executable.
        if (bodyForDeterminism != null || operation.startsWith("rts:")) {
            String material = operation + "|" + (bodyForDeterminism == null ? "" : identityJson(bodyForDeterminism));
            return prefix + "d:" + sha256(material.getBytes(StandardCharsets.UTF_8));
        }
        return prefix + "r:" + UUID.randomUUID();
    }

    /** Serializes the request body for the key, omitting {@code eventTime} when present. */
    private String identityJson(Object body) {
        JsonNode node = mapper.valueToTree(body);
        if (node != null && node.isObject()) {
            ObjectNode copy = ((ObjectNode) node).deepCopy();
            copy.remove("eventTime");
            node = copy;
        }
        return mapper.writeValueAsString(node);
    }

    private String summarize(JsonNode body) {
        if (body == null) {
            return null;
        }
        ObjectNode summary = mapper.createObjectNode();
        ArrayNode fields = summary.putArray("topLevelFields");
        if (body.isObject()) {
            body.propertyNames().forEach(fields::add);
        }
        String text = mapper.writeValueAsString(body);
        summary.put("bytes", text.length());
        summary.put("sha256", sha256(text.getBytes(StandardCharsets.UTF_8)));
        return summary.toString();
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw MyntraException.invalid(field + " is required");
        }
        return value.trim();
    }

    private static String firstNonBlank(String first, String second) {
        return first != null && !first.isBlank() ? first.trim() : second;
    }

    private static String normalizeContentType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return "application/octet-stream";
        }
        String base = contentType.split(";")[0].trim().toLowerCase();
        return base.length() > 120 ? "application/octet-stream" : base;
    }

    private static String extension(String contentType) {
        return switch (contentType) {
            case "application/pdf" -> ".pdf";
            case "image/png" -> ".png";
            case "image/jpeg" -> ".jpg";
            default -> ".bin";
        };
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private MyntraDtos.OrderLinkResponse toResponse(MyntraOrderLink link) {
        return new MyntraDtos.OrderLinkResponse(
                link.getId(), link.getChannelConnectionId(), link.getOrderId(), link.getSellerOrderId(), link.getCreatedAt());
    }

    private MyntraDtos.PacketRefResponse toResponse(MyntraPacketRef ref) {
        return new MyntraDtos.PacketRefResponse(
                ref.getId(),
                ref.getChannelConnectionId(),
                ref.getOrderId(),
                ref.getPacketId(),
                ref.getTrackingNumber(),
                ref.getStatus().name(),
                ref.getRawSummary(),
                ref.getUpdatedAt());
    }

    private MyntraDtos.DocumentResponse toResponse(MyntraDocument doc) {
        return new MyntraDtos.DocumentResponse(
                doc.getId(),
                doc.getChannelConnectionId(),
                doc.getPacketId(),
                doc.getDocType().name(),
                doc.getContentType(),
                doc.getByteSize(),
                doc.getChecksum(),
                doc.getCreatedAt());
    }
}
