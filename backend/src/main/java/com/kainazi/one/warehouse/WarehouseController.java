package com.kainazi.one.warehouse;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class WarehouseController {

    private final WarehouseService warehouseService;

    public WarehouseController(WarehouseService warehouseService) {
        this.warehouseService = warehouseService;
    }

    @GetMapping("/api/warehouses")
    public WarehouseDtos.WarehousePageResponse list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) WarehouseStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return warehouseService.list(q, status, page, size);
    }

    @PostMapping("/api/warehouses")
    @ResponseStatus(HttpStatus.CREATED)
    public WarehouseDtos.WarehouseResponse create(@Valid @RequestBody WarehouseDtos.WarehouseRequest request) {
        return warehouseService.create(request);
    }

    @GetMapping("/api/warehouses/{id}")
    public WarehouseDtos.WarehouseResponse get(@PathVariable UUID id) {
        return warehouseService.get(id);
    }

    @PutMapping("/api/warehouses/{id}")
    public WarehouseDtos.WarehouseResponse update(
            @PathVariable UUID id, @Valid @RequestBody WarehouseDtos.WarehouseRequest request) {
        return warehouseService.update(id, request);
    }

    @PatchMapping("/api/warehouses/{id}/status")
    public WarehouseDtos.WarehouseResponse updateStatus(
            @PathVariable UUID id, @Valid @RequestBody WarehouseDtos.WarehouseStatusRequest request) {
        return warehouseService.updateStatus(id, request);
    }

    @GetMapping("/api/warehouses/{warehouseId}/mappings")
    public List<WarehouseDtos.MappingResponse> listMappings(@PathVariable UUID warehouseId) {
        return warehouseService.listMappings(warehouseId);
    }

    @PostMapping("/api/warehouses/{warehouseId}/mappings")
    @ResponseStatus(HttpStatus.CREATED)
    public WarehouseDtos.MappingResponse createMapping(
            @PathVariable UUID warehouseId, @Valid @RequestBody WarehouseDtos.MappingRequest request) {
        return warehouseService.createMapping(warehouseId, request);
    }

    @PutMapping("/api/warehouse-mappings/{id}")
    public WarehouseDtos.MappingResponse updateMapping(
            @PathVariable UUID id, @Valid @RequestBody WarehouseDtos.MappingUpdateRequest request) {
        return warehouseService.updateMapping(id, request);
    }

    @DeleteMapping("/api/warehouse-mappings/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMapping(@PathVariable UUID id) {
        warehouseService.deleteMapping(id);
    }
}
