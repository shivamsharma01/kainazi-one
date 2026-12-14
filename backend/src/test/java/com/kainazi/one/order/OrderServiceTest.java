package com.kainazi.one.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.kainazi.one.channel.ChannelAuthStatus;
import com.kainazi.one.channel.ChannelAuthType;
import com.kainazi.one.channel.ChannelConnectionService;
import com.kainazi.one.channel.ChannelConnectionStatus;
import com.kainazi.one.channel.ChannelDtos;
import com.kainazi.one.channel.ChannelSyncHealth;
import com.kainazi.one.channel.ChannelType;
import com.kainazi.one.inventory.InventoryDtos;
import com.kainazi.one.inventory.InventoryService;
import com.kainazi.one.inventory.ReservationStatus;
import com.kainazi.one.product.CatalogStatus;
import com.kainazi.one.product.ProductDtos;
import com.kainazi.one.product.ProductService;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.warehouse.WarehouseDtos;
import com.kainazi.one.warehouse.WarehouseService;
import com.kainazi.one.warehouse.WarehouseStatus;
import com.kainazi.one.web.ApiException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private SalesOrderRepository orders;

    @Mock
    private OrderItemRepository items;

    @Mock
    private OrderStatusHistoryRepository history;

    @Mock
    private ChannelConnectionService channels;

    @Mock
    private ProductService products;

    @Mock
    private WarehouseService warehouses;

    @Mock
    private InventoryService inventory;

    private OrderService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID channelId = UUID.randomUUID();
    private final UUID skuId = UUID.randomUUID();
    private final UUID productId = UUID.randomUUID();
    private final UUID warehouseId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new OrderService(
                orders, items, history, channels, products, warehouses, inventory, null, null, null);
        // Replace self with the same instance for unit tests that need direct calls.
        service = new OrderService(
                orders, items, history, channels, products, warehouses, inventory, null, null, service);
        TenantContext.set(new TenantContext.TenantPrincipal(userId, tenantId, "OWNER", "owner@example.com"));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void createsManualOrderWithBackendTotalsAndSnapshots() {
        when(channels.get(channelId)).thenReturn(channel());
        when(products.requireActiveSku(skuId)).thenReturn(sku());
        when(warehouses.requireActiveWarehouse(warehouseId)).thenReturn(warehouse());
        when(products.getProduct(productId)).thenReturn(product());
        when(orders.existsByTenantIdAndInternalOrderNumber(eq(tenantId), any())).thenReturn(false);
        when(orders.saveAndFlush(any(SalesOrder.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(items.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(history.save(any(OrderStatusHistory.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(items.findByOrderIdAndTenantIdOrderByCreatedAtAsc(any(), eq(tenantId)))
                .thenAnswer(invocation -> List.of(sampleItem((UUID) invocation.getArgument(0))));
        when(inventory.listActiveReservationsForReference(any())).thenReturn(List.of());

        OrderDtos.OrderResponse response = service.create(createRequest());

        assertEquals(OrderStatus.NEW, response.status());
        assertEquals(OrderSource.MANUAL, response.orderSource());
        assertEquals(new BigDecimal("20.00"), response.subtotal());
        assertEquals(new BigDecimal("23.00"), response.totalAmount());
        assertEquals("Black Tee", response.items().getFirst().productName());
        assertEquals("TEE-M", response.items().getFirst().sellerSkuCode());
        verify(inventory, never()).reserve(any());
    }

    @Test
    void orderTotalIncludesLineDiscountAndTax() {
        when(channels.get(channelId)).thenReturn(channel());
        when(products.requireActiveSku(skuId)).thenReturn(sku());
        when(warehouses.requireActiveWarehouse(warehouseId)).thenReturn(warehouse());
        when(products.getProduct(productId)).thenReturn(product());
        when(orders.existsByTenantIdAndInternalOrderNumber(eq(tenantId), any())).thenReturn(false);
        when(orders.saveAndFlush(any(SalesOrder.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(items.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(history.save(any(OrderStatusHistory.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(items.findByOrderIdAndTenantIdOrderByCreatedAtAsc(any(), eq(tenantId)))
                .thenAnswer(invocation -> List.of(sampleItem((UUID) invocation.getArgument(0))));
        when(inventory.listActiveReservationsForReference(any())).thenReturn(List.of());

        OrderDtos.CreateOrderRequest request = new OrderDtos.CreateOrderRequest(
                channelId,
                null,
                Instant.now(),
                "Buyer",
                "buyer@example.com",
                null,
                shipping(),
                null,
                "INR",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("20.00"),
                null,
                List.of(new OrderDtos.CreateOrderItemRequest(
                        skuId,
                        warehouseId,
                        2,
                        new BigDecimal("100.00"),
                        new BigDecimal("10.00"),
                        new BigDecimal("5.00"))));

        OrderDtos.OrderResponse response = service.create(request);

        // Subtotal stays gross (2×100); total uses line net 195 + shipping 20 (F-06).
        assertEquals(new BigDecimal("200.00"), response.subtotal());
        assertEquals(new BigDecimal("215.00"), response.totalAmount());
    }

    @Test
    void rejectsInvalidItemQuantity() {
        when(channels.get(channelId)).thenReturn(channel());
        OrderDtos.CreateOrderRequest request = new OrderDtos.CreateOrderRequest(
                channelId,
                null,
                Instant.now(),
                "Buyer",
                null,
                null,
                shipping(),
                null,
                "INR",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                null,
                List.of(new OrderDtos.CreateOrderItemRequest(
                        skuId, warehouseId, 0, new BigDecimal("10.00"), BigDecimal.ZERO, BigDecimal.ZERO)));
        ApiException ex = assertThrows(ApiException.class, () -> service.create(request));
        assertEquals(400, ex.getStatus());
    }

    @Test
    void confirmsAndReservesAggregatedStock() {
        SalesOrder order = sampleOrder(OrderStatus.NEW);
        when(orders.findByIdAndTenantIdForUpdate(orderId, tenantId)).thenReturn(Optional.of(order));
        when(items.findByOrderIdAndTenantIdOrderByCreatedAtAsc(orderId, tenantId))
                .thenReturn(List.of(sampleItem(orderId), sampleItem(orderId)));
        when(inventory.listActiveReservationsForReference(orderId.toString())).thenReturn(List.of());
        when(inventory.reserve(any())).thenAnswer(invocation -> {
            InventoryDtos.ReserveRequest req = invocation.getArgument(0);
            return new InventoryDtos.ReservationResponse(
                    UUID.randomUUID(),
                    tenantId,
                    req.skuId(),
                    req.warehouseId(),
                    UUID.randomUUID(),
                    req.referenceId(),
                    req.quantity(),
                    ReservationStatus.ACTIVE,
                    Instant.now(),
                    Instant.now());
        });
        when(orders.save(order)).thenReturn(order);
        when(history.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(channels.get(channelId)).thenReturn(channel());

        OrderDtos.OrderResponse response =
                service.confirm(orderId, new OrderDtos.TransitionRequest("Ready"));

        assertEquals(OrderStatus.CONFIRMED, response.status());
        ArgumentCaptor<InventoryDtos.ReserveRequest> reserve = ArgumentCaptor.forClass(InventoryDtos.ReserveRequest.class);
        verify(inventory).reserve(reserve.capture());
        assertEquals(4, reserve.getValue().quantity());
        assertEquals(orderId.toString(), reserve.getValue().referenceId());
    }

    @Test
    void confirmationFailsWhenStockInsufficient() {
        SalesOrder order = sampleOrder(OrderStatus.NEW);
        when(orders.findByIdAndTenantIdForUpdate(orderId, tenantId)).thenReturn(Optional.of(order));
        when(items.findByOrderIdAndTenantIdOrderByCreatedAtAsc(orderId, tenantId))
                .thenReturn(List.of(sampleItem(orderId)));
        when(inventory.listActiveReservationsForReference(orderId.toString())).thenReturn(List.of());
        when(inventory.reserve(any())).thenThrow(new ApiException(409, "Insufficient available stock for reservation"));

        ApiException ex = assertThrows(
                ApiException.class, () -> service.confirm(orderId, new OrderDtos.TransitionRequest(null)));
        assertEquals(409, ex.getStatus());
        assertEquals(OrderStatus.NEW, order.getStatus());
    }

    @Test
    void cancelsConfirmedOrderAndReleasesReservations() {
        SalesOrder order = sampleOrder(OrderStatus.CONFIRMED);
        when(orders.findByIdAndTenantIdForUpdate(orderId, tenantId)).thenReturn(Optional.of(order));
        when(inventory.releaseAllForReference(orderId.toString(), "Order cancelled: Customer request"))
                .thenReturn(List.of());
        when(orders.save(order)).thenReturn(order);
        when(history.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(items.findByOrderIdAndTenantIdOrderByCreatedAtAsc(orderId, tenantId))
                .thenReturn(List.of(sampleItem(orderId)));
        when(channels.get(channelId)).thenReturn(channel());
        when(inventory.listActiveReservationsForReference(orderId.toString())).thenReturn(List.of());

        OrderDtos.OrderResponse response =
                service.cancel(orderId, new OrderDtos.CancelRequest("Customer request"));

        assertEquals(OrderStatus.CANCELLED, response.status());
        verify(inventory).releaseAllForReference(orderId.toString(), "Order cancelled: Customer request");
    }

    @Test
    void rejectsDuplicateConfirmation() {
        SalesOrder order = sampleOrder(OrderStatus.CONFIRMED);
        when(orders.findByIdAndTenantIdForUpdate(orderId, tenantId)).thenReturn(Optional.of(order));
        ApiException ex = assertThrows(
                ApiException.class, () -> service.confirm(orderId, new OrderDtos.TransitionRequest(null)));
        assertEquals(409, ex.getStatus());
        verify(inventory, never()).reserve(any());
    }

    @Test
    void holdsThenConfirms() {
        SalesOrder order = sampleOrder(OrderStatus.NEW);
        when(orders.findByIdAndTenantIdForUpdate(orderId, tenantId)).thenReturn(Optional.of(order));
        when(orders.save(order)).thenReturn(order);
        when(history.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(items.findByOrderIdAndTenantIdOrderByCreatedAtAsc(orderId, tenantId))
                .thenReturn(List.of(sampleItem(orderId)));
        when(channels.get(channelId)).thenReturn(channel());
        when(inventory.listActiveReservationsForReference(orderId.toString())).thenReturn(List.of());
        when(inventory.reserve(any())).thenAnswer(invocation -> {
            InventoryDtos.ReserveRequest req = invocation.getArgument(0);
            return new InventoryDtos.ReservationResponse(
                    UUID.randomUUID(),
                    tenantId,
                    req.skuId(),
                    req.warehouseId(),
                    UUID.randomUUID(),
                    req.referenceId(),
                    req.quantity(),
                    ReservationStatus.ACTIVE,
                    Instant.now(),
                    Instant.now());
        });

        service.hold(orderId, new OrderDtos.TransitionRequest("Awaiting payment"));
        assertEquals(OrderStatus.ON_HOLD, order.getStatus());
        verify(inventory, never()).reserve(any());

        service.confirm(orderId, new OrderDtos.TransitionRequest(null));
        assertEquals(OrderStatus.CONFIRMED, order.getStatus());
        verify(inventory).reserve(any());
    }

    @Test
    void aggregatesBulkResultsIndependently() {
        UUID okId = UUID.randomUUID();
        UUID badId = UUID.randomUUID();
        OrderService spySelf = org.mockito.Mockito.mock(OrderService.class);
        OrderService bulkService = new OrderService(
                orders, items, history, channels, products, warehouses, inventory, null, null, spySelf);

        when(spySelf.confirm(eq(okId), any()))
                .thenReturn(detail(okId, OrderStatus.CONFIRMED));
        when(spySelf.confirm(eq(badId), any())).thenThrow(new ApiException(409, "Insufficient available stock"));
        when(spySelf.get(badId)).thenReturn(detail(badId, OrderStatus.NEW));

        OrderDtos.BulkActionResponse response = bulkService.bulkAction(new OrderDtos.BulkActionRequest(
                List.of(okId, badId), OrderBulkAction.CONFIRM, null));

        assertEquals(2, response.results().size());
        assertEquals(true, response.results().get(0).success());
        assertEquals(false, response.results().get(1).success());
        assertEquals("Insufficient available stock", response.results().get(1).message());
    }

    @Test
    void exportCsvEscapesFormulaInjectionAndSpecialCharacters() {
        UUID formulaId = UUID.randomUUID();
        UUID commaId = UUID.randomUUID();
        UUID unicodeId = UUID.randomUUID();
        OrderService spySelf = org.mockito.Mockito.mock(OrderService.class);
        OrderService bulkService = new OrderService(
                orders, items, history, channels, products, warehouses, inventory, null, null, spySelf);

        when(spySelf.get(formulaId))
                .thenReturn(detailWithExternal(formulaId, OrderStatus.NEW, "ORD-F", "=cmd|A1"));
        when(spySelf.get(commaId))
                .thenReturn(detailWithExternal(commaId, OrderStatus.CONFIRMED, "ORD,1", "  +2"));
        when(spySelf.get(unicodeId))
                .thenReturn(detailWithExternal(unicodeId, OrderStatus.NEW, "注文-1", "正常"));

        OrderDtos.BulkActionResponse response = bulkService.bulkAction(new OrderDtos.BulkActionRequest(
                List.of(formulaId, commaId, unicodeId), OrderBulkAction.EXPORT, null));

        String csv = response.exportCsv();
        assertEquals(true, csv.startsWith("orderId,internalOrderNumber,status,externalOrderId\n"));
        assertEquals(true, csv.contains("'=cmd|A1"));
        assertEquals(true, csv.contains("\"ORD,1\""));
        assertEquals(true, csv.contains("'  +2"));
        assertEquals(true, csv.contains("注文-1"));
        assertEquals(true, csv.contains("正常"));
        assertEquals(false, csv.contains("\n=cmd"));
    }

    private OrderDtos.CreateOrderRequest createRequest() {
        return new OrderDtos.CreateOrderRequest(
                channelId,
                null,
                Instant.now(),
                "Buyer",
                "buyer@example.com",
                null,
                shipping(),
                null,
                "INR",
                BigDecimal.ZERO,
                new BigDecimal("1.00"),
                new BigDecimal("2.00"),
                null,
                List.of(new OrderDtos.CreateOrderItemRequest(
                        skuId, warehouseId, 2, new BigDecimal("10.00"), BigDecimal.ZERO, BigDecimal.ZERO)));
    }

    private OrderDtos.AddressDto shipping() {
        return new OrderDtos.AddressDto("1 Road", null, "Delhi", "Delhi", "110001", "India");
    }

    private SalesOrder sampleOrder(OrderStatus status) {
        Instant now = Instant.now();
        return new SalesOrder(
                orderId,
                tenantId,
                channelId,
                null,
                "ORD-1",
                OrderSource.MANUAL,
                status,
                now,
                "Buyer",
                null,
                null,
                "1 Road",
                null,
                "Delhi",
                "Delhi",
                "110001",
                "India",
                null,
                null,
                null,
                null,
                null,
                null,
                "INR",
                new BigDecimal("20.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("20.00"),
                null,
                now,
                now);
    }

    private OrderItem sampleItem(UUID oid) {
        return new OrderItem(
                UUID.randomUUID(),
                tenantId,
                oid,
                skuId,
                warehouseId,
                "TEE-M",
                "Black Tee",
                2,
                new BigDecimal("10.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("20.00"),
                Instant.now());
    }

    private OrderDtos.OrderResponse detail(UUID id, OrderStatus status) {
        return detailWithExternal(id, status, "ORD-X", null);
    }

    private OrderDtos.OrderResponse detailWithExternal(
            UUID id, OrderStatus status, String internalOrderNumber, String externalOrderId) {
        return new OrderDtos.OrderResponse(
                id,
                tenantId,
                channelId,
                "Myntra Main",
                externalOrderId,
                internalOrderNumber,
                OrderSource.MANUAL,
                status,
                Instant.now(),
                "Buyer",
                null,
                null,
                new OrderDtos.AddressResponse("1", null, "Delhi", "Delhi", "110001", "India"),
                null,
                "INR",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                null,
                null,
                List.of(),
                List.of(),
                Instant.now(),
                Instant.now());
    }

    private ChannelDtos.ChannelResponse channel() {
        Instant now = Instant.now();
        return new ChannelDtos.ChannelResponse(
                channelId,
                tenantId,
                ChannelType.MYNTRA,
                "Myntra Main",
                null,
                ChannelConnectionStatus.ACTIVE,
                ChannelAuthType.NONE,
                ChannelAuthStatus.NOT_CONFIGURED,
                false,
                null,
                null,
                null,
                ChannelSyncHealth.UNKNOWN,
                null,
                now,
                now);
    }

    private ProductDtos.SkuResponse sku() {
        Instant now = Instant.now();
        return new ProductDtos.SkuResponse(
                skuId, productId, tenantId, "TEE-M", null, null, CatalogStatus.ACTIVE, now, now);
    }

    private ProductDtos.ProductResponse product() {
        Instant now = Instant.now();
        return new ProductDtos.ProductResponse(
                productId, tenantId, "Black Tee", null, null, CatalogStatus.ACTIVE, now, now);
    }

    private WarehouseDtos.WarehouseResponse warehouse() {
        Instant now = Instant.now();
        return new WarehouseDtos.WarehouseResponse(
                warehouseId,
                tenantId,
                "Delhi Main",
                "DEL",
                null,
                "1",
                null,
                "Delhi",
                "Delhi",
                "110001",
                "India",
                null,
                null,
                WarehouseStatus.ACTIVE,
                0,
                now,
                now);
    }
}
