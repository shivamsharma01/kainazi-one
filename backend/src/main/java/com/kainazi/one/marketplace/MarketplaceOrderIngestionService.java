package com.kainazi.one.marketplace;

import com.kainazi.one.channel.ChannelConnection;
import com.kainazi.one.channel.ChannelConnectionService;
import com.kainazi.one.channel.ChannelSyncHealth;
import com.kainazi.one.marketplace.adapter.MarketplaceAdapter;
import com.kainazi.one.marketplace.adapter.MarketplaceAdapterRegistry;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.NormalizedOrder;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.NormalizedOrderItem;
import com.kainazi.one.order.OrderDtos;
import com.kainazi.one.order.OrderService;
import com.kainazi.one.product.ProductService;
import com.kainazi.one.warehouse.WarehouseService;
import com.kainazi.one.web.ApiException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MarketplaceOrderIngestionService {

    private final ChannelConnectionService channels;
    private final MarketplaceAdapterRegistry adapters;
    private final MarketplaceCredentialService credentials;
    private final MarketplaceSyncService syncs;
    private final OrderService orders;
    private final ProductService products;
    private final WarehouseService warehouses;

    public MarketplaceOrderIngestionService(
            ChannelConnectionService channels,
            MarketplaceAdapterRegistry adapters,
            MarketplaceCredentialService credentials,
            MarketplaceSyncService syncs,
            OrderService orders,
            ProductService products,
            WarehouseService warehouses) {
        this.channels = channels;
        this.adapters = adapters;
        this.credentials = credentials;
        this.syncs = syncs;
        this.orders = orders;
        this.products = products;
        this.warehouses = warehouses;
    }

    /** Not transactional around HTTP: sync begin/complete commit independently; order create uses its own TX. */
    public MarketplaceDtos.ImportOrderResponse importOrder(UUID connectionId, String externalOrderId) {
        ChannelConnection connection = channels.requireActiveOwnedEntity(connectionId);
        MarketplaceAdapter adapter = adapters.require(connection.getChannelType());
        if (!adapter.supports(MarketplaceCapability.FETCH_ORDER_DETAIL)) {
            throw new ApiException(400, "Adapter does not support order fetch");
        }
        String idempotencyKey = "order-import:" + connectionId + ":" + externalOrderId.trim();
        Optional<MarketplaceSyncOperation> existing = syncs.findSucceededByIdempotency(idempotencyKey);
        if (existing.isPresent()) {
            OrderDtos.OrderResponse order = orders
                    .findByExternalOrderId(connectionId, externalOrderId)
                    .orElseThrow(() -> new ApiException(500, "Succeeded sync missing imported order"));
            return new MarketplaceDtos.ImportOrderResponse(syncs.get(existing.get().getId()), order);
        }

        Optional<OrderDtos.OrderResponse> already = orders.findByExternalOrderId(connectionId, externalOrderId);
        if (already.isPresent()) {
            MarketplaceSyncOperation op = syncs.begin(
                    connection,
                    SyncOperationType.ORDER_IMPORT,
                    SyncDirection.INBOUND,
                    idempotencyKey,
                    UUID.randomUUID().toString());
            OrderDtos.OrderResponse order = syncs.complete(
                    op, attempt -> already.get(), o -> "Duplicate external order mapped to " + o.id());
            connection.markSync(ChannelSyncHealth.HEALTHY, Instant.now());
            channels.save(connection);
            return new MarketplaceDtos.ImportOrderResponse(syncs.get(op.getId()), order);
        }

        MarketplaceSyncOperation operation = syncs.begin(
                connection,
                SyncOperationType.ORDER_IMPORT,
                SyncDirection.INBOUND,
                idempotencyKey,
                UUID.randomUUID().toString());

        try {
            OrderDtos.OrderResponse created = syncs.complete(
                    operation,
                    attempt -> {
                        String creds = credentials.decryptCredentials(connection);
                        NormalizedOrder normalized = adapter.fetchOrderDetail(creds, externalOrderId.trim());
                        return createFromNormalized(connection, normalized);
                    },
                    order -> "Imported order " + order.internalOrderNumber());
            connection.markSync(ChannelSyncHealth.HEALTHY, Instant.now());
            channels.save(connection);
            return new MarketplaceDtos.ImportOrderResponse(syncs.get(operation.getId()), created);
        } catch (RuntimeException ex) {
            connection.markSync(ChannelSyncHealth.FAILING, Instant.now());
            channels.save(connection);
            throw ex;
        }
    }

    @Transactional
    public OrderDtos.OrderResponse ingestNormalized(ChannelConnection connection, NormalizedOrder normalized) {
        Optional<OrderDtos.OrderResponse> existing =
                orders.findByExternalOrderId(connection.getId(), normalized.externalOrderId());
        if (existing.isPresent()) {
            return existing.get();
        }
        return createFromNormalized(connection, normalized);
    }

    private OrderDtos.OrderResponse createFromNormalized(ChannelConnection connection, NormalizedOrder normalized) {
        if (normalized.items() == null || normalized.items().isEmpty()) {
            throw new ApiException(422, "Marketplace order has no line items");
        }
        List<OrderDtos.CreateOrderItemRequest> items = new ArrayList<>();
        for (NormalizedOrderItem line : normalized.items()) {
            UUID skuId = products.resolveSkuIdByExternal(connection.getId(), line.externalSkuId());
            UUID warehouseId =
                    warehouses.resolveWarehouseIdByExternal(connection.getId(), line.externalWarehouseId());
            items.add(new OrderDtos.CreateOrderItemRequest(
                    skuId,
                    warehouseId,
                    line.quantity(),
                    line.unitPrice() == null ? BigDecimal.ZERO : line.unitPrice(),
                    line.discount(),
                    line.tax()));
        }
        var shipping = normalized.shippingAddress();
        OrderDtos.CreateOrderRequest request = new OrderDtos.CreateOrderRequest(
                connection.getId(),
                normalized.externalOrderId(),
                normalized.orderDate(),
                normalized.customerName(),
                normalized.customerEmail(),
                normalized.customerPhone(),
                new OrderDtos.AddressDto(
                        shipping.line1(),
                        shipping.line2(),
                        shipping.city(),
                        shipping.state(),
                        shipping.postalCode(),
                        shipping.country()),
                null,
                normalized.currency(),
                normalized.discountAmount(),
                normalized.taxAmount(),
                normalized.shippingAmount(),
                normalized.notes(),
                items);
        return orders.createChannelImport(request);
    }
}
