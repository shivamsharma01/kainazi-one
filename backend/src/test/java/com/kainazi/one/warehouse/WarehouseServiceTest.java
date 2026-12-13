package com.kainazi.one.warehouse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.kainazi.one.channel.ChannelConnectionService;
import com.kainazi.one.fulfillment.FulfillmentService;
import com.kainazi.one.inventory.InventoryService;
import com.kainazi.one.tenancy.TenantContext;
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
class WarehouseServiceTest {

    @Mock
    private WarehouseRepository warehouses;

    @Mock
    private ChannelWarehouseMappingRepository mappings;

    @Mock
    private ChannelConnectionService channelConnections;

    @Mock
    private InventoryService inventory;

    @Mock
    private FulfillmentService fulfillment;

    private WarehouseService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new WarehouseService(warehouses, mappings, channelConnections, inventory, fulfillment);
        TenantContext.set(new TenantContext.TenantPrincipal(userId, tenantId, "OWNER", "owner@example.com"));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void createsWarehouseForCurrentTenant() {
        when(warehouses.existsByTenantIdAndCode(tenantId, "DEL-MAIN")).thenReturn(false);
        when(warehouses.save(any(Warehouse.class))).thenAnswer(invocation -> invocation.getArgument(0));

        WarehouseDtos.WarehouseResponse created = service.create(request(" Delhi Main ", " DEL-MAIN "));

        ArgumentCaptor<Warehouse> captor = ArgumentCaptor.forClass(Warehouse.class);
        verify(warehouses).save(captor.capture());
        assertEquals(tenantId, captor.getValue().getTenantId());
        assertEquals("Delhi Main", created.name());
        assertEquals("DEL-MAIN", created.code());
        assertEquals("New Delhi", created.city());
        assertEquals(WarehouseStatus.ACTIVE, created.status());
        assertEquals(0, created.mappingCount());
    }

    @Test
    void rejectsBlankWarehouseCode() {
        ApiException ex = assertThrows(ApiException.class, () -> service.create(request("Delhi Main", " ")));
        assertEquals(400, ex.getStatus());
        verify(warehouses, never()).save(any());
    }

    @Test
    void rejectsDuplicateWarehouseCode() {
        when(warehouses.existsByTenantIdAndCode(tenantId, "DEL-MAIN")).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class, () -> service.create(request("Delhi Main", "DEL-MAIN")));
        assertEquals(409, ex.getStatus());
        verify(warehouses, never()).save(any());
    }

    @Test
    void updatesWarehouseDetailsAndCode() {
        Warehouse existing = warehouse(WarehouseStatus.ACTIVE);
        when(warehouses.findByIdAndTenantId(existing.getId(), tenantId)).thenReturn(Optional.of(existing));
        when(warehouses.existsByTenantIdAndCodeAndIdNot(tenantId, "DEL-02", existing.getId())).thenReturn(false);
        when(warehouses.save(existing)).thenReturn(existing);
        when(mappings.countByWarehouseIdAndTenantId(existing.getId(), tenantId)).thenReturn(2L);

        WarehouseDtos.WarehouseResponse updated = service.update(existing.getId(), request("Delhi Hub", "DEL-02"));
        assertEquals("Delhi Hub", updated.name());
        assertEquals("DEL-02", updated.code());
        assertEquals(2, updated.mappingCount());
    }

    @Test
    void activatesAndDeactivatesWarehouse() {
        Warehouse existing = warehouse(WarehouseStatus.ACTIVE);
        when(warehouses.findByIdAndTenantId(existing.getId(), tenantId)).thenReturn(Optional.of(existing));
        when(warehouses.save(existing)).thenReturn(existing);
        when(mappings.countByWarehouseIdAndTenantId(existing.getId(), tenantId)).thenReturn(0L);

        WarehouseDtos.WarehouseResponse inactive = service.updateStatus(
                existing.getId(), new WarehouseDtos.WarehouseStatusRequest(WarehouseStatus.INACTIVE));
        assertEquals(WarehouseStatus.INACTIVE, inactive.status());
        verify(fulfillment).assertNoOpenFulfillmentWork(existing.getId());
        verify(inventory).assertWarehouseClearForDeactivation(existing.getId());

        WarehouseDtos.WarehouseResponse active = service.updateStatus(
                existing.getId(), new WarehouseDtos.WarehouseStatusRequest(WarehouseStatus.ACTIVE));
        assertEquals(WarehouseStatus.ACTIVE, active.status());
    }

    @Test
    void refusesDeactivationWhenInventoryReportsBlockingBalances() {
        Warehouse existing = warehouse(WarehouseStatus.ACTIVE);
        when(warehouses.findByIdAndTenantId(existing.getId(), tenantId)).thenReturn(Optional.of(existing));
        org.mockito.Mockito.doThrow(new ApiException(409, "Cannot deactivate a warehouse that still holds on-hand stock or reservations"))
                .when(inventory)
                .assertWarehouseClearForDeactivation(existing.getId());

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.updateStatus(
                        existing.getId(), new WarehouseDtos.WarehouseStatusRequest(WarehouseStatus.INACTIVE)));
        assertEquals(409, ex.getStatus());
        verify(warehouses, never()).save(any());
    }

    @Test
    void createsChannelWarehouseMapping() {
        Warehouse existing = warehouse(WarehouseStatus.ACTIVE);
        UUID connectionId = UUID.randomUUID();
        when(warehouses.findByIdAndTenantId(existing.getId(), tenantId)).thenReturn(Optional.of(existing));
        when(mappings.existsByChannelConnectionIdAndExternalWarehouseId(connectionId, "MN-DEL-001")).thenReturn(false);
        when(mappings.save(any(ChannelWarehouseMapping.class))).thenAnswer(invocation -> invocation.getArgument(0));

        WarehouseDtos.MappingResponse created = service.createMapping(
                existing.getId(),
                new WarehouseDtos.MappingRequest(connectionId, " MN-DEL-001 ", " Myntra Delhi "));

        verify(channelConnections).requireOwnedConnection(connectionId);
        assertEquals(existing.getId(), created.warehouseId());
        assertEquals("MN-DEL-001", created.externalWarehouseId());
        assertEquals("Myntra Delhi", created.externalWarehouseName());
        assertEquals(WarehouseMappingStatus.ACTIVE, created.status());
    }

    @Test
    void rejectsDuplicateExternalWarehouseMapping() {
        Warehouse existing = warehouse(WarehouseStatus.ACTIVE);
        UUID connectionId = UUID.randomUUID();
        when(warehouses.findByIdAndTenantId(existing.getId(), tenantId)).thenReturn(Optional.of(existing));
        when(mappings.existsByChannelConnectionIdAndExternalWarehouseId(connectionId, "MN-DEL-001")).thenReturn(true);

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.createMapping(
                        existing.getId(), new WarehouseDtos.MappingRequest(connectionId, "MN-DEL-001", null)));
        assertEquals(409, ex.getStatus());
        verify(mappings, never()).save(any());
    }

    @Test
    void rejectsMappingToUnownedChannelConnection() {
        Warehouse existing = warehouse(WarehouseStatus.ACTIVE);
        UUID connectionId = UUID.randomUUID();
        when(warehouses.findByIdAndTenantId(existing.getId(), tenantId)).thenReturn(Optional.of(existing));
        org.mockito.Mockito.doThrow(new ApiException(404, "Channel connection not found"))
                .when(channelConnections)
                .requireOwnedConnection(connectionId);

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.createMapping(
                        existing.getId(), new WarehouseDtos.MappingRequest(connectionId, "MN-DEL-001", null)));
        assertEquals(404, ex.getStatus());
        verify(mappings, never()).save(any());
    }

    @Test
    void updatesAndRemovesMapping() {
        ChannelWarehouseMapping mapping = mapping();
        when(mappings.findByIdAndTenantId(mapping.getId(), tenantId)).thenReturn(Optional.of(mapping));
        when(mappings.existsByChannelConnectionIdAndExternalWarehouseIdAndIdNot(
                        mapping.getChannelConnectionId(), "MN-DEL-002", mapping.getId()))
                .thenReturn(false);
        when(mappings.save(mapping)).thenReturn(mapping);

        WarehouseDtos.MappingResponse updated = service.updateMapping(
                mapping.getId(),
                new WarehouseDtos.MappingUpdateRequest("MN-DEL-002", "Delhi 2", WarehouseMappingStatus.INACTIVE));
        assertEquals("MN-DEL-002", updated.externalWarehouseId());
        assertEquals(WarehouseMappingStatus.INACTIVE, updated.status());

        service.deleteMapping(mapping.getId());
        verify(mappings).delete(mapping);
    }

    @Test
    void hidesWarehousesFromAnotherTenant() {
        UUID id = UUID.randomUUID();
        when(warehouses.findByIdAndTenantId(id, tenantId)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class, () -> service.get(id));
        assertEquals(404, ex.getStatus());
    }

    private WarehouseDtos.WarehouseRequest request(String name, String code) {
        return new WarehouseDtos.WarehouseRequest(
                name,
                code,
                "Primary stock location",
                "12 Industrial Road",
                "Unit 4",
                "New Delhi",
                "Delhi",
                "110001",
                "India",
                "Ops Lead",
                "9999999999");
    }

    private Warehouse warehouse(WarehouseStatus status) {
        Instant now = Instant.now();
        return new Warehouse(
                UUID.randomUUID(),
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
                status,
                now,
                now);
    }

    private ChannelWarehouseMapping mapping() {
        Instant now = Instant.now();
        return new ChannelWarehouseMapping(
                UUID.randomUUID(),
                tenantId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                "MN-DEL-001",
                "Myntra Delhi",
                WarehouseMappingStatus.ACTIVE,
                now,
                now);
    }
}
