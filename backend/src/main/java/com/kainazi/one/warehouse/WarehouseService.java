package com.kainazi.one.warehouse;

import com.kainazi.one.channel.ChannelConnectionService;
import com.kainazi.one.fulfillment.FulfillmentService;
import com.kainazi.one.inventory.InventoryService;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import com.kainazi.one.web.PageSorts;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WarehouseService {

    private final WarehouseRepository warehouses;
    private final ChannelWarehouseMappingRepository mappings;
    private final ChannelConnectionService channelConnections;
    private final InventoryService inventory;
    private final FulfillmentService fulfillment;

    public WarehouseService(
            WarehouseRepository warehouses,
            ChannelWarehouseMappingRepository mappings,
            ChannelConnectionService channelConnections,
            @Lazy InventoryService inventory,
            @Lazy FulfillmentService fulfillment) {
        this.warehouses = warehouses;
        this.mappings = mappings;
        this.channelConnections = channelConnections;
        this.inventory = inventory;
        this.fulfillment = fulfillment;
    }

    @Transactional(readOnly = true)
    public WarehouseDtos.WarehousePageResponse list(String query, WarehouseStatus status, int page, int size) {
        requirePage(page, size);
        UUID tenantId = TenantContext.tenantId();
        PageRequest pageable = PageRequest.of(page, size, PageSorts.desc("createdAt"));
        String search = normalizeQuery(query);
        Page<Warehouse> result;
        if (search == null && status == null) {
            result = warehouses.findByTenantId(tenantId, pageable);
        } else if (search == null) {
            result = warehouses.findByTenantIdAndStatus(tenantId, status, pageable);
        } else if (status == null) {
            result = warehouses.searchByTenantId(tenantId, search, pageable);
        } else {
            result = warehouses.searchByTenantIdAndStatus(tenantId, status, search, pageable);
        }
        Map<UUID, Long> counts = mappingCounts(tenantId, result.getContent());
        return new WarehouseDtos.WarehousePageResponse(
                result.getContent().stream()
                        .map(warehouse -> toWarehouse(warehouse, counts.getOrDefault(warehouse.getId(), 0L)))
                        .toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public WarehouseDtos.WarehouseResponse get(UUID id) {
        Warehouse warehouse = requireWarehouse(id);
        return toWarehouse(warehouse, mappings.countByWarehouseIdAndTenantId(warehouse.getId(), warehouse.getTenantId()));
    }

    /** Best-effort name lookup for list enrichment; missing warehouses are omitted rather than failing the list. */
    @Transactional(readOnly = true)
    public Optional<String> findName(UUID id) {
        return warehouses.findByIdAndTenantId(id, TenantContext.tenantId()).map(Warehouse::getName);
    }

    /** Batch name lookup for list enrichment (one query). Missing IDs are omitted. */
    @Transactional(readOnly = true)
    public Map<UUID, String> findNames(Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> names = new HashMap<>();
        for (Warehouse warehouse : warehouses.findByTenantIdAndIdIn(TenantContext.tenantId(), ids)) {
            names.put(warehouse.getId(), warehouse.getName());
        }
        return names;
    }

    @Transactional(readOnly = true)
    public WarehouseDtos.WarehouseResponse requireActiveWarehouse(UUID id) {
        Warehouse warehouse = requireWarehouse(id);
        if (warehouse.getStatus() == WarehouseStatus.INACTIVE) {
            throw new ApiException(400, "Inactive warehouses cannot receive stock operations");
        }
        return toWarehouse(
                warehouse, mappings.countByWarehouseIdAndTenantId(warehouse.getId(), warehouse.getTenantId()));
    }

    @Transactional(readOnly = true)
    public UUID resolveWarehouseIdByExternal(UUID channelConnectionId, String externalWarehouseId) {
        if (externalWarehouseId == null || externalWarehouseId.isBlank()) {
            throw new ApiException(422, "External warehouse id is required");
        }
        return mappings
                .findByTenantIdAndChannelConnectionIdAndExternalWarehouseIdAndStatus(
                        TenantContext.tenantId(),
                        channelConnectionId,
                        externalWarehouseId.trim(),
                        WarehouseMappingStatus.ACTIVE)
                .map(ChannelWarehouseMapping::getWarehouseId)
                .orElseThrow(() -> new ApiException(
                        422,
                        "No ACTIVE channel warehouse mapping for external warehouse "
                                + externalWarehouseId.trim()));
    }

    @Transactional
    public WarehouseDtos.WarehouseResponse create(WarehouseDtos.WarehouseRequest request) {
        UUID tenantId = TenantContext.tenantId();
        String code = requireText(request.code(), "Warehouse code is required");
        if (warehouses.existsByTenantIdAndCode(tenantId, code)) {
            throw new ApiException(409, "That warehouse code is already used");
        }
        Instant now = Instant.now();
        Warehouse saved = warehouses.save(new Warehouse(
                UUID.randomUUID(),
                tenantId,
                requireText(request.name(), "Warehouse name is required"),
                code,
                blankToNull(request.description()),
                requireText(request.addressLine1(), "Address line 1 is required"),
                blankToNull(request.addressLine2()),
                requireText(request.city(), "City is required"),
                requireText(request.state(), "State is required"),
                requireText(request.postalCode(), "Postal code is required"),
                requireText(request.country(), "Country is required"),
                blankToNull(request.contactPerson()),
                blankToNull(request.contactPhone()),
                WarehouseStatus.ACTIVE,
                now,
                now));
        return toWarehouse(saved, 0);
    }

    @Transactional
    public WarehouseDtos.WarehouseResponse update(UUID id, WarehouseDtos.WarehouseRequest request) {
        Warehouse warehouse = requireWarehouse(id);
        String code = requireText(request.code(), "Warehouse code is required");
        if (warehouses.existsByTenantIdAndCodeAndIdNot(warehouse.getTenantId(), code, warehouse.getId())) {
            throw new ApiException(409, "That warehouse code is already used");
        }
        warehouse.update(
                requireText(request.name(), "Warehouse name is required"),
                code,
                blankToNull(request.description()),
                requireText(request.addressLine1(), "Address line 1 is required"),
                blankToNull(request.addressLine2()),
                requireText(request.city(), "City is required"),
                requireText(request.state(), "State is required"),
                requireText(request.postalCode(), "Postal code is required"),
                requireText(request.country(), "Country is required"),
                blankToNull(request.contactPerson()),
                blankToNull(request.contactPhone()),
                Instant.now());
        Warehouse saved = warehouses.save(warehouse);
        return toWarehouse(saved, mappings.countByWarehouseIdAndTenantId(saved.getId(), saved.getTenantId()));
    }

    @Transactional
    public WarehouseDtos.WarehouseResponse updateStatus(UUID id, WarehouseDtos.WarehouseStatusRequest request) {
        if (request.status() == null) {
            throw new ApiException(400, "Warehouse status is required");
        }
        Warehouse warehouse = requireWarehouse(id);
        // P3-8: refuse deactivation while stock, reservations, or open fulfillment work remain.
        // Inactive warehouses already reject new stock ops / allocations; stranding inventory is unsafe.
        // Return restock / write-off also require an active receiving warehouse (kept intentional).
        if (request.status() == WarehouseStatus.INACTIVE && warehouse.getStatus() != WarehouseStatus.INACTIVE) {
            // Open fulfillment first (more specific), then stock/reservation balances.
            fulfillment.assertNoOpenFulfillmentWork(id);
            inventory.assertWarehouseClearForDeactivation(id);
        }
        warehouse.changeStatus(request.status(), Instant.now());
        Warehouse saved = warehouses.save(warehouse);
        return toWarehouse(saved, mappings.countByWarehouseIdAndTenantId(saved.getId(), saved.getTenantId()));
    }

    @Transactional(readOnly = true)
    public List<WarehouseDtos.MappingResponse> listMappings(UUID warehouseId) {
        requireWarehouse(warehouseId);
        return mappings.findByWarehouseIdAndTenantIdOrderByCreatedAtAsc(warehouseId, TenantContext.tenantId()).stream()
                .map(this::toMapping)
                .toList();
    }

    @Transactional
    public WarehouseDtos.MappingResponse createMapping(UUID warehouseId, WarehouseDtos.MappingRequest request) {
        Warehouse warehouse = requireWarehouse(warehouseId);
        if (request.channelConnectionId() == null) {
            throw new ApiException(400, "Channel connection is required");
        }
        channelConnections.requireOwnedConnection(request.channelConnectionId());
        String externalWarehouseId = requireText(request.externalWarehouseId(), "External warehouse id is required");
        if (mappings.existsByChannelConnectionIdAndExternalWarehouseId(
                request.channelConnectionId(), externalWarehouseId)) {
            throw new ApiException(409, "That external warehouse is already mapped on this channel connection");
        }
        Instant now = Instant.now();
        ChannelWarehouseMapping saved = mappings.save(new ChannelWarehouseMapping(
                UUID.randomUUID(),
                warehouse.getTenantId(),
                warehouse.getId(),
                request.channelConnectionId(),
                externalWarehouseId,
                blankToNull(request.externalWarehouseName()),
                WarehouseMappingStatus.ACTIVE,
                now,
                now));
        return toMapping(saved);
    }

    @Transactional
    public WarehouseDtos.MappingResponse updateMapping(UUID id, WarehouseDtos.MappingUpdateRequest request) {
        ChannelWarehouseMapping mapping = requireMapping(id);
        String externalWarehouseId = requireText(request.externalWarehouseId(), "External warehouse id is required");
        if (mappings.existsByChannelConnectionIdAndExternalWarehouseIdAndIdNot(
                mapping.getChannelConnectionId(), externalWarehouseId, mapping.getId())) {
            throw new ApiException(409, "That external warehouse is already mapped on this channel connection");
        }
        WarehouseMappingStatus status = request.status() == null ? mapping.getStatus() : request.status();
        mapping.update(externalWarehouseId, blankToNull(request.externalWarehouseName()), status, Instant.now());
        return toMapping(mappings.save(mapping));
    }

    @Transactional
    public void deleteMapping(UUID id) {
        mappings.delete(requireMapping(id));
    }

    private Map<UUID, Long> mappingCounts(UUID tenantId, List<Warehouse> items) {
        Map<UUID, Long> counts = new HashMap<>();
        if (items.isEmpty()) {
            return counts;
        }
        List<UUID> ids = items.stream().map(Warehouse::getId).toList();
        for (ChannelWarehouseMappingRepository.WarehouseMappingCount count : mappings.countByWarehouseIds(tenantId, ids)) {
            counts.put(count.getWarehouseId(), count.getMappingCount());
        }
        return counts;
    }

    private Warehouse requireWarehouse(UUID id) {
        return warehouses.findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Warehouse not found"));
    }

    private ChannelWarehouseMapping requireMapping(UUID id) {
        return mappings.findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Warehouse mapping not found"));
    }

    private void requirePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(400, "Page must be 0 or greater and size must be between 1 and 100");
        }
    }

    private String requireText(String value, String message) {
        if (value == null || value.trim().isEmpty()) {
            throw new ApiException(400, message);
        }
        return value.trim();
    }

    private String normalizeQuery(String query) {
        if (query == null) {
            return null;
        }
        String trimmed = query.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private WarehouseDtos.WarehouseResponse toWarehouse(Warehouse warehouse, long mappingCount) {
        return new WarehouseDtos.WarehouseResponse(
                warehouse.getId(),
                warehouse.getTenantId(),
                warehouse.getName(),
                warehouse.getCode(),
                warehouse.getDescription(),
                warehouse.getAddressLine1(),
                warehouse.getAddressLine2(),
                warehouse.getCity(),
                warehouse.getState(),
                warehouse.getPostalCode(),
                warehouse.getCountry(),
                warehouse.getContactPerson(),
                warehouse.getContactPhone(),
                warehouse.getStatus(),
                mappingCount,
                warehouse.getCreatedAt(),
                warehouse.getUpdatedAt());
    }

    private WarehouseDtos.MappingResponse toMapping(ChannelWarehouseMapping mapping) {
        return new WarehouseDtos.MappingResponse(
                mapping.getId(),
                mapping.getTenantId(),
                mapping.getWarehouseId(),
                mapping.getChannelConnectionId(),
                mapping.getExternalWarehouseId(),
                mapping.getExternalWarehouseName(),
                mapping.getStatus(),
                mapping.getCreatedAt(),
                mapping.getUpdatedAt());
    }
}
