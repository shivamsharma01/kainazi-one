package com.kainazi.one.marketplace;

import com.kainazi.one.channel.ChannelConnection;
import com.kainazi.one.channel.ChannelConnectionService;
import com.kainazi.one.channel.ChannelDtos;
import com.kainazi.one.channel.ChannelType;
import com.kainazi.one.marketplace.adapter.MarketplaceAdapterRegistry;
import com.kainazi.one.marketplace.adapter.MockMarketplaceAdapter;
import jakarta.validation.Valid;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/marketplace")
public class MarketplaceController {

    private final MarketplaceAdapterRegistry adapters;
    private final MarketplaceCredentialService credentials;
    private final MarketplaceSyncService syncs;
    private final MarketplaceOrderIngestionService ingestion;
    private final MarketplaceInboundEventService inboundEvents;
    private final MarketplaceOutboundSyncService outbound;
    private final MockMarketplaceAdapter mockAdapter;
    private final ChannelConnectionService channels;

    public MarketplaceController(
            MarketplaceAdapterRegistry adapters,
            MarketplaceCredentialService credentials,
            MarketplaceSyncService syncs,
            MarketplaceOrderIngestionService ingestion,
            MarketplaceInboundEventService inboundEvents,
            MarketplaceOutboundSyncService outbound,
            MockMarketplaceAdapter mockAdapter,
            ChannelConnectionService channels) {
        this.adapters = adapters;
        this.credentials = credentials;
        this.syncs = syncs;
        this.ingestion = ingestion;
        this.inboundEvents = inboundEvents;
        this.outbound = outbound;
        this.mockAdapter = mockAdapter;
        this.channels = channels;
    }

    @GetMapping("/adapters")
    public List<MarketplaceDtos.AdapterInfoResponse> listAdapters() {
        return Arrays.stream(ChannelType.values())
                .map(adapters::require)
                .map(adapter -> new MarketplaceDtos.AdapterInfoResponse(
                        adapter.marketplaceCode().name(),
                        adapter.integrationVersion(),
                        adapter.authenticationType().name(),
                        adapter.capabilities()))
                .toList();
    }

    @PutMapping("/connections/{connectionId}/credentials")
    @PreAuthorize("hasRole('OWNER')")
    public ChannelDtos.ChannelResponse upsertCredentials(
            @PathVariable UUID connectionId, @Valid @RequestBody MarketplaceDtos.UpsertCredentialsRequest request) {
        return credentials.upsertCredentials(connectionId, request);
    }

    @PostMapping("/connections/{connectionId}/authenticate")
    @PreAuthorize("hasRole('OWNER')")
    public ChannelDtos.ChannelResponse authenticate(@PathVariable UUID connectionId) {
        return credentials.authenticate(connectionId);
    }

    @GetMapping("/sync-operations")
    public MarketplaceDtos.SyncPageResponse listSync(
            @RequestParam(required = false) UUID channelConnectionId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return syncs.list(channelConnectionId, page, size);
    }

    @GetMapping("/sync-operations/{id}")
    public MarketplaceDtos.SyncOperationResponse getSync(@PathVariable UUID id) {
        return syncs.get(id);
    }

    @GetMapping("/sync-operations/{id}/attempts")
    public List<MarketplaceDtos.SyncAttemptResponse> listAttempts(@PathVariable UUID id) {
        return syncs.listAttempts(id);
    }

    @GetMapping("/inbound-events")
    public MarketplaceDtos.InboundEventPageResponse listEvents(
            @RequestParam(required = false) UUID channelConnectionId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return inboundEvents.list(channelConnectionId, page, size);
    }

    @GetMapping("/inbound-events/{id}")
    public MarketplaceDtos.InboundEventResponse getEvent(@PathVariable UUID id) {
        return inboundEvents.get(id);
    }

    @PostMapping("/inbound-events/{id}/replay")
    public MarketplaceDtos.InboundEventResponse replay(@PathVariable UUID id) {
        return inboundEvents.replay(id);
    }

    @PostMapping("/connections/{connectionId}/orders/import")
    public MarketplaceDtos.ImportOrderResponse importOrder(
            @PathVariable UUID connectionId, @Valid @RequestBody MarketplaceDtos.ImportOrderRequest request) {
        return ingestion.importOrder(connectionId, request.externalOrderId());
    }

    @PostMapping("/connections/{connectionId}/inventory/push")
    public MarketplaceDtos.SyncOperationResponse pushInventory(
            @PathVariable UUID connectionId, @Valid @RequestBody MarketplaceDtos.PushInventoryRequest request) {
        return outbound.pushInventory(connectionId, request);
    }

    @PostMapping("/connections/{connectionId}/fulfillment/push")
    public MarketplaceDtos.SyncOperationResponse pushFulfillment(
            @PathVariable UUID connectionId, @Valid @RequestBody MarketplaceDtos.PushFulfillmentRequest request) {
        return outbound.pushFulfillment(connectionId, request);
    }

    @PostMapping("/connections/{connectionId}/mock/seed-order")
    @ResponseStatus(HttpStatus.CREATED)
    public MarketplaceDtos.ImportOrderResponse seedAndImport(
            @PathVariable UUID connectionId, @Valid @RequestBody MarketplaceDtos.MockSeedOrderRequest request) {
        ChannelConnection connection = channels.requireActiveOwnedEntity(connectionId);
        mockAdapter.seedOrder(connection.getTenantId(), connection.getId(), request);
        return ingestion.importOrder(connectionId, request.externalOrderId());
    }

    @PostMapping("/connections/{connectionId}/mock/events")
    @ResponseStatus(HttpStatus.CREATED)
    public MarketplaceDtos.InboundEventResponse mockEvent(
            @PathVariable UUID connectionId, @Valid @RequestBody MarketplaceDtos.MockInboundEventRequest request) {
        return inboundEvents.ingestMockEvent(connectionId, request);
    }
}
