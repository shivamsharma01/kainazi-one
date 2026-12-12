package com.kainazi.one.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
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
class InventoryRestockTest {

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

    private InventoryService inventory;

    private final UUID tenantId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID skuId = UUID.randomUUID();
    private final UUID warehouseId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        inventory = new InventoryService(
                balances, movements, reservations, products, warehouses, orders, balanceInitializer);
        TenantContext.set(new TenantContext.TenantPrincipal(userId, tenantId, "OWNER", "owner@example.com"));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void restockIncreasesOnHandWithCustomerReturnMovement() {
        stubActiveSkuAndWarehouse();
        InventoryBalance balance =
                new InventoryBalance(UUID.randomUUID(), tenantId, skuId, warehouseId, 5, 0, Instant.now(), Instant.now());
        when(balances.findForUpdate(tenantId, skuId, warehouseId)).thenReturn(Optional.of(balance));
        when(balances.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(movements.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        InventoryDtos.BalanceResponse response = inventory.restock(new InventoryDtos.RestockRequest(
                skuId, warehouseId, 2, InventoryMovementType.CUSTOMER_RETURN, "ret-1", "restock ok"));

        assertEquals(7, response.onHandQuantity());
        ArgumentCaptor<InventoryMovement> movement = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(movements).save(movement.capture());
        assertEquals(InventoryMovementType.CUSTOMER_RETURN, movement.getValue().getMovementType());
        assertEquals(2, movement.getValue().getQuantity());
        assertEquals("ret-1", movement.getValue().getReferenceId());
    }

    @Test
    void restockAllowsRtoMovementType() {
        stubActiveSkuAndWarehouse();
        InventoryBalance balance =
                new InventoryBalance(UUID.randomUUID(), tenantId, skuId, warehouseId, 1, 0, Instant.now(), Instant.now());
        when(balances.findForUpdate(tenantId, skuId, warehouseId)).thenReturn(Optional.of(balance));
        when(balances.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(movements.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        inventory.restock(new InventoryDtos.RestockRequest(
                skuId, warehouseId, 1, InventoryMovementType.RTO_RESTOCK, "rto-1", null));

        ArgumentCaptor<InventoryMovement> movement = ArgumentCaptor.forClass(InventoryMovement.class);
        verify(movements).save(movement.capture());
        assertEquals(InventoryMovementType.RTO_RESTOCK, movement.getValue().getMovementType());
    }

    @Test
    void restockRejectsNonReturnMovementTypes() {
        ApiException ex = assertThrows(
                ApiException.class,
                () -> inventory.restock(new InventoryDtos.RestockRequest(
                        skuId, warehouseId, 1, InventoryMovementType.STOCK_IN, "ret-1", null)));
        assertEquals(400, ex.getStatus());
    }

    private void stubActiveSkuAndWarehouse() {
        when(products.getSku(skuId))
                .thenReturn(new ProductDtos.SkuResponse(
                        skuId,
                        UUID.randomUUID(),
                        tenantId,
                        "SKU-1",
                        null,
                        null,
                        CatalogStatus.ACTIVE,
                        Instant.now(),
                        Instant.now()));
        when(warehouses.requireActiveWarehouse(warehouseId))
                .thenReturn(new WarehouseDtos.WarehouseResponse(
                        warehouseId,
                        tenantId,
                        "WH",
                        "WH-1",
                        null,
                        "1 St",
                        null,
                        "City",
                        "ST",
                        "00000",
                        "IN",
                        null,
                        null,
                        WarehouseStatus.ACTIVE,
                        0,
                        Instant.now(),
                        Instant.now()));
        when(movements.existsByTenantIdAndMovementTypeAndReferenceId(any(), any(), any())).thenReturn(false);
    }
}
