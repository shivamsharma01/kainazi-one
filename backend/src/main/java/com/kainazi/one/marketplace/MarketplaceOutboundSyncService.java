package com.kainazi.one.marketplace;

import com.kainazi.one.channel.ChannelConnection;
import com.kainazi.one.channel.ChannelConnectionService;
import com.kainazi.one.channel.ChannelSyncHealth;
import com.kainazi.one.marketplace.adapter.MarketplaceAdapter;
import com.kainazi.one.marketplace.adapter.MarketplaceAdapterRegistry;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.FulfillmentUpdate;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.InventoryUpdate;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.OutboundResult;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.ShipmentUpdate;
import com.kainazi.one.web.ApiException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MarketplaceOutboundSyncService {

    private final ChannelConnectionService channels;
    private final MarketplaceAdapterRegistry adapters;
    private final MarketplaceCredentialService credentials;
    private final MarketplaceSyncService syncs;

    public MarketplaceOutboundSyncService(
            ChannelConnectionService channels,
            MarketplaceAdapterRegistry adapters,
            MarketplaceCredentialService credentials,
            MarketplaceSyncService syncs) {
        this.channels = channels;
        this.adapters = adapters;
        this.credentials = credentials;
        this.syncs = syncs;
    }

    @Transactional
    public MarketplaceDtos.SyncOperationResponse pushInventory(
            UUID connectionId, MarketplaceDtos.PushInventoryRequest request) {
        ChannelConnection connection = channels.requireActiveOwnedEntity(connectionId);
        MarketplaceAdapter adapter = adapters.require(connection.getChannelType());
        if (!adapter.supports(MarketplaceCapability.PUSH_INVENTORY)) {
            throw new ApiException(400, "Adapter does not support inventory push");
        }
        String idempotencyKey = normalizeKey(
                request.idempotencyKey(), "inv-push:" + connectionId + ":" + Instant.now().toEpochMilli());
        Optional<MarketplaceSyncOperation> existing = syncs.findSucceededByIdempotency(idempotencyKey);
        if (existing.isPresent()) {
            return syncs.get(existing.get().getId());
        }
        MarketplaceSyncOperation operation = syncs.begin(
                connection,
                SyncOperationType.INVENTORY_SYNC,
                SyncDirection.OUTBOUND,
                idempotencyKey,
                UUID.randomUUID().toString());
        syncs.complete(
                operation,
                attempt -> {
                    List<InventoryUpdate> updates = request.items().stream()
                            .map(item -> new InventoryUpdate(
                                    item.externalSkuId(), item.externalWarehouseId(), item.availableQuantity()))
                            .toList();
                    OutboundResult result =
                            adapter.pushInventory(credentials.decryptCredentials(connection), updates);
                    requireSuccess(result);
                    return result;
                },
                result -> "Pushed " + request.items().size() + " inventory rows");
        connection.markSync(ChannelSyncHealth.HEALTHY, Instant.now());
        channels.save(connection);
        return syncs.get(operation.getId());
    }

    @Transactional
    public MarketplaceDtos.SyncOperationResponse pushFulfillment(
            UUID connectionId, MarketplaceDtos.PushFulfillmentRequest request) {
        ChannelConnection connection = channels.requireActiveOwnedEntity(connectionId);
        MarketplaceAdapter adapter = adapters.require(connection.getChannelType());
        if (!adapter.supports(MarketplaceCapability.PUSH_FULFILLMENT)) {
            throw new ApiException(400, "Adapter does not support fulfillment push");
        }
        String idempotencyKey = normalizeKey(
                request.idempotencyKey(),
                "ff-push:" + connectionId + ":" + request.externalOrderId() + ":" + request.status());
        Optional<MarketplaceSyncOperation> existing = syncs.findSucceededByIdempotency(idempotencyKey);
        if (existing.isPresent()) {
            return syncs.get(existing.get().getId());
        }
        MarketplaceSyncOperation operation = syncs.begin(
                connection,
                SyncOperationType.FULFILLMENT_SYNC,
                SyncDirection.OUTBOUND,
                idempotencyKey,
                UUID.randomUUID().toString());
        syncs.complete(
                operation,
                attempt -> {
                    OutboundResult result = adapter.pushFulfillment(
                            credentials.decryptCredentials(connection),
                            new FulfillmentUpdate(
                                    request.externalOrderId(),
                                    request.status(),
                                    request.trackingNumber(),
                                    request.carrierName()));
                    requireSuccess(result);
                    return result;
                },
                result -> "Pushed fulfillment for " + request.externalOrderId());
        connection.markSync(ChannelSyncHealth.HEALTHY, Instant.now());
        channels.save(connection);
        return syncs.get(operation.getId());
    }

    @Transactional
    public MarketplaceDtos.SyncOperationResponse pushShipment(
            UUID connectionId, String externalOrderId, String trackingNumber, String carrierName, String status) {
        ChannelConnection connection = channels.requireActiveOwnedEntity(connectionId);
        MarketplaceAdapter adapter = adapters.require(connection.getChannelType());
        if (!adapter.supports(MarketplaceCapability.PUSH_SHIPMENT)) {
            throw new ApiException(400, "Adapter does not support shipment push");
        }
        String idempotencyKey = "ship-push:" + connectionId + ":" + externalOrderId + ":" + trackingNumber;
        Optional<MarketplaceSyncOperation> existing = syncs.findSucceededByIdempotency(idempotencyKey);
        if (existing.isPresent()) {
            return syncs.get(existing.get().getId());
        }
        MarketplaceSyncOperation operation = syncs.begin(
                connection,
                SyncOperationType.SHIPMENT_SYNC,
                SyncDirection.OUTBOUND,
                idempotencyKey,
                UUID.randomUUID().toString());
        syncs.complete(
                operation,
                attempt -> {
                    OutboundResult result = adapter.pushShipment(
                            credentials.decryptCredentials(connection),
                            new ShipmentUpdate(externalOrderId, trackingNumber, carrierName, status));
                    requireSuccess(result);
                    return result;
                },
                result -> "Pushed shipment for " + externalOrderId);
        connection.markSync(ChannelSyncHealth.HEALTHY, Instant.now());
        channels.save(connection);
        return syncs.get(operation.getId());
    }

    private void requireSuccess(OutboundResult result) {
        if (!result.success()) {
            throw new ApiException(
                    result.retryable() ? 502 : 400,
                    result.errorMessage() == null ? "Outbound marketplace sync failed" : result.errorMessage());
        }
    }

    private String normalizeKey(String key, String fallback) {
        if (key == null || key.isBlank()) {
            return fallback;
        }
        return key.trim();
    }
}
