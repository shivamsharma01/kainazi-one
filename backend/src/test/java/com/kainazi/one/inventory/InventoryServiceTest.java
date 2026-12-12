package com.kainazi.one.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.kainazi.one.order.SalesOrderRepository;
import com.kainazi.one.product.CatalogStatus;
import com.kainazi.one.product.ProductDtos;
import com.kainazi.one.product.ProductService;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.warehouse.WarehouseDtos;
import com.kainazi.one.warehouse.WarehouseService;
import com.kainazi.one.warehouse.WarehouseStatus;
import com.kainazi.one.web.ApiException;
import java.time.Instant;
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
class InventoryServiceTest {

    @Mock
    private InventoryBalanceRepository balances;

    @Mock
    private InventoryMovementRepository movements;

    @Mock
    private InventoryReservationRepository reservations;

    @Mock
    private ProductService products;

    @Mock
    private WarehouseService warehouses;

    @Mock
    private SalesOrderRepository orders;

    @Mock
    private InventoryBalanceInitializer balanceInitializer;

    private InventoryService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID skuId = UUID.randomUUID();
    private final UUID warehouseId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new InventoryService(
                balances, movements, reservations, products, warehouses, orders, balanceInitializer);
        TenantContext.set(new TenantContext.TenantPrincipal(userId, tenantId, "OWNER", "owner@example.com"));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void receivesStockAndRecordsOpeningMovement() {
        stubActiveSkuAndWarehouse();
        InventoryBalance created = balance(0, 0);
        when(balances.findForUpdate(tenantId, skuId, warehouseId)).thenReturn(Optional.of(created));
        when(balances.save(any(InventoryBalance.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(movements.save(any(InventoryMovement.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InventoryDtos.BalanceResponse response =
                service.receive(new InventoryDtos.StockMoveRequest(skuId, warehouseId, 10, null, null));

        assertEquals(10, response.onHandQuantity());
        assertEquals(0, response.reservedQuantity());
        assertEquals(10, response.availableQuantity());
        verify(balanceInitializer).ensureExists(tenantId, skuId, warehouseId);
        ArgumentCaptor<InventoryMovement> movement = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(movements).save(movement.capture());
        assertEquals(InventoryMovementType.OPENING_STOCK, movement.getValue().getMovementType());
    }

    @Test
    void issuesStockWithoutGoingBelowReserved() {
        stubActiveSkuAndWarehouse();
        InventoryBalance existing = balance(10, 4);
        when(balances.findForUpdate(tenantId, skuId, warehouseId)).thenReturn(Optional.of(existing));
        when(balances.save(existing)).thenReturn(existing);
        when(movements.save(any(InventoryMovement.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InventoryDtos.BalanceResponse response =
                service.issue(new InventoryDtos.StockMoveRequest(skuId, warehouseId, 5, "Ship", null));

        assertEquals(5, response.onHandQuantity());
        assertEquals(4, response.reservedQuantity());
        assertEquals(1, response.availableQuantity());
    }

    @Test
    void rejectsIssueThatWouldBreachReservedStock() {
        stubActiveSkuAndWarehouse();
        InventoryBalance existing = balance(10, 8);
        when(balances.findForUpdate(tenantId, skuId, warehouseId)).thenReturn(Optional.of(existing));

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.issue(new InventoryDtos.StockMoveRequest(skuId, warehouseId, 3, null, null)));
        assertEquals(409, ex.getStatus());
        verify(movements, never()).save(any());
    }

    @Test
    void adjustsStockWithReason() {
        stubActiveSkuAndWarehouse();
        InventoryBalance existing = balance(10, 0);
        when(balances.findForUpdate(tenantId, skuId, warehouseId)).thenReturn(Optional.of(existing));
        when(balances.save(existing)).thenReturn(existing);
        when(movements.save(any(InventoryMovement.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InventoryDtos.BalanceResponse response = service.adjust(new InventoryDtos.AdjustStockRequest(
                skuId, warehouseId, 2, InventoryMovementType.ADJUSTMENT_OUT, "Damaged units", null));

        assertEquals(8, response.onHandQuantity());
        ArgumentCaptor<InventoryMovement> movement = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(movements).save(movement.capture());
        assertEquals("Damaged units", movement.getValue().getReason());
    }

    @Test
    void reservesAvailableStock() {
        stubActiveSkuAndWarehouse();
        InventoryBalance existing = balance(10, 1);
        when(balances.findForUpdate(tenantId, skuId, warehouseId)).thenReturn(Optional.of(existing));
        when(reservations.existsByTenantIdAndSkuIdAndWarehouseIdAndReferenceIdAndStatus(
                        tenantId, skuId, warehouseId, "ORD-1", ReservationStatus.ACTIVE))
                .thenReturn(false);
        when(balances.save(existing)).thenReturn(existing);
        when(reservations.save(any(InventoryReservation.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(movements.save(any(InventoryMovement.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InventoryDtos.ReservationResponse response =
                service.reserve(new InventoryDtos.ReserveRequest(skuId, warehouseId, 3, "ORD-1", "Hold"));

        assertEquals(3, response.quantity());
        assertEquals(ReservationStatus.ACTIVE, response.status());
        assertEquals(4, existing.getReservedQuantity());
        assertEquals(6, existing.getAvailableQuantity());
    }

    @Test
    void rejectsReservationBeyondAvailable() {
        stubActiveSkuAndWarehouse();
        InventoryBalance existing = balance(5, 3);
        when(balances.findForUpdate(tenantId, skuId, warehouseId)).thenReturn(Optional.of(existing));
        when(reservations.existsByTenantIdAndSkuIdAndWarehouseIdAndReferenceIdAndStatus(
                        tenantId, skuId, warehouseId, "ORD-1", ReservationStatus.ACTIVE))
                .thenReturn(false);

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.reserve(new InventoryDtos.ReserveRequest(skuId, warehouseId, 3, "ORD-1", null)));
        assertEquals(409, ex.getStatus());
    }

    @Test
    void rejectsDuplicateActiveReservation() {
        stubActiveSkuAndWarehouse();
        when(reservations.existsByTenantIdAndSkuIdAndWarehouseIdAndReferenceIdAndStatus(
                        tenantId, skuId, warehouseId, "ORD-1", ReservationStatus.ACTIVE))
                .thenReturn(true);

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.reserve(new InventoryDtos.ReserveRequest(skuId, warehouseId, 1, "ORD-1", null)));
        assertEquals(409, ex.getStatus());
        verify(balances, never()).findForUpdate(any(), any(), any());
    }

    @Test
    void releasesActiveReservation() {
        when(products.getSku(skuId)).thenReturn(sku());
        when(warehouses.get(warehouseId)).thenReturn(warehouse());
        InventoryBalance existing = balance(10, 4);
        InventoryReservation reservation = new InventoryReservation(
                UUID.randomUUID(),
                tenantId,
                skuId,
                warehouseId,
                existing.getId(),
                "ORD-1",
                4,
                ReservationStatus.ACTIVE,
                Instant.now(),
                Instant.now());
        when(balances.findForUpdate(tenantId, skuId, warehouseId)).thenReturn(Optional.of(existing));
        when(reservations.findActiveForUpdate(tenantId, skuId, warehouseId, "ORD-1", ReservationStatus.ACTIVE))
                .thenReturn(Optional.of(reservation));
        when(balances.save(existing)).thenReturn(existing);
        when(reservations.save(reservation)).thenReturn(reservation);
        when(movements.save(any(InventoryMovement.class))).thenAnswer(invocation -> invocation.getArgument(0));

        InventoryDtos.ReservationResponse response =
                service.release(new InventoryDtos.ReleaseReservationRequest(skuId, warehouseId, "ORD-1", null));

        assertEquals(ReservationStatus.RELEASED, response.status());
        assertEquals(0, existing.getReservedQuantity());
        assertEquals(10, existing.getAvailableQuantity());
    }

    @Test
    void rejectsManualReleaseOfOrderOwnedReservation() {
        when(products.getSku(skuId)).thenReturn(sku());
        when(warehouses.get(warehouseId)).thenReturn(warehouse());
        UUID orderId = UUID.randomUUID();
        when(orders.existsByIdAndTenantId(orderId, tenantId)).thenReturn(true);

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.release(new InventoryDtos.ReleaseReservationRequest(
                        skuId, warehouseId, orderId.toString(), null)));
        assertEquals(409, ex.getStatus());
        verify(balances, never()).findForUpdate(any(), any(), any());
        verify(reservations, never()).findActiveForUpdate(any(), any(), any(), any(), any());
    }

    @Test
    void rejectsInvalidQuantity() {
        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.receive(new InventoryDtos.StockMoveRequest(skuId, warehouseId, 0, null, null)));
        assertEquals(400, ex.getStatus());
    }

    @Test
    void propagatesArchivedSkuRejection() {
        when(products.requireActiveSku(skuId)).thenThrow(new ApiException(400, "Archived SKUs cannot receive stock operations"));

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.receive(new InventoryDtos.StockMoveRequest(skuId, warehouseId, 1, null, null)));
        assertEquals(400, ex.getStatus());
    }

    @Test
    void propagatesInactiveWarehouseRejection() {
        when(products.requireActiveSku(skuId)).thenReturn(sku());
        when(warehouses.requireActiveWarehouse(warehouseId))
                .thenThrow(new ApiException(400, "Inactive warehouses cannot receive stock operations"));

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.receive(new InventoryDtos.StockMoveRequest(skuId, warehouseId, 1, null, null)));
        assertEquals(400, ex.getStatus());
    }

    private void stubActiveSkuAndWarehouse() {
        when(products.requireActiveSku(skuId)).thenReturn(sku());
        when(warehouses.requireActiveWarehouse(warehouseId)).thenReturn(warehouse());
    }

    private ProductDtos.SkuResponse sku() {
        Instant now = Instant.now();
        return new ProductDtos.SkuResponse(
                skuId, UUID.randomUUID(), tenantId, "TSHIRT-BLK-M", null, null, CatalogStatus.ACTIVE, now, now);
    }

    private WarehouseDtos.WarehouseResponse warehouse() {
        Instant now = Instant.now();
        return new WarehouseDtos.WarehouseResponse(
                warehouseId,
                tenantId,
                "Delhi Main",
                "DEL-MAIN",
                null,
                "12 Industrial Road",
                null,
                "New Delhi",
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

    private InventoryBalance balance(int onHand, int reserved) {
        Instant now = Instant.now();
        return new InventoryBalance(UUID.randomUUID(), tenantId, skuId, warehouseId, onHand, reserved, now, now);
    }
}
