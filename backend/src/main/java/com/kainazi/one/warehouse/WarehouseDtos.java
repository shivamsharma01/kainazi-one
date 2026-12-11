package com.kainazi.one.warehouse;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class WarehouseDtos {

    private WarehouseDtos() {
    }

    public record WarehouseRequest(
            @NotBlank @Size(max = 160) String name,
            @NotBlank @Size(max = 80) String code,
            @Size(max = 1000) String description,
            @NotBlank @Size(max = 200) String addressLine1,
            @Size(max = 200) String addressLine2,
            @NotBlank @Size(max = 100) String city,
            @NotBlank @Size(max = 100) String state,
            @NotBlank @Size(max = 32) String postalCode,
            @NotBlank @Size(max = 100) String country,
            @Size(max = 120) String contactPerson,
            @Size(max = 40) String contactPhone) {
    }

    public record WarehouseStatusRequest(@NotNull WarehouseStatus status) {
    }

    public record WarehouseResponse(
            UUID id,
            UUID tenantId,
            String name,
            String code,
            String description,
            String addressLine1,
            String addressLine2,
            String city,
            String state,
            String postalCode,
            String country,
            String contactPerson,
            String contactPhone,
            WarehouseStatus status,
            long mappingCount,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record WarehousePageResponse(
            List<WarehouseResponse> items,
            int page,
            int size,
            long totalItems,
            int totalPages) {
    }

    public record MappingRequest(
            @NotNull UUID channelConnectionId,
            @NotBlank @Size(max = 120) String externalWarehouseId,
            @Size(max = 160) String externalWarehouseName) {
    }

    public record MappingUpdateRequest(
            @NotBlank @Size(max = 120) String externalWarehouseId,
            @Size(max = 160) String externalWarehouseName,
            WarehouseMappingStatus status) {
    }

    public record MappingResponse(
            UUID id,
            UUID tenantId,
            UUID warehouseId,
            UUID channelConnectionId,
            String externalWarehouseId,
            String externalWarehouseName,
            WarehouseMappingStatus status,
            Instant createdAt,
            Instant updatedAt) {
    }
}
