package com.kainazi.one.product;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ProductDtos {

    private ProductDtos() {
    }

    public record ProductRequest(
            @NotBlank @Size(max = 160) String name,
            @Size(max = 1000) String description,
            @Size(max = 120) String brand) {
    }

    public record ProductResponse(
            UUID id,
            UUID tenantId,
            String name,
            String description,
            String brand,
            CatalogStatus status,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record ProductPageResponse(
            List<ProductResponse> items,
            int page,
            int size,
            long totalItems,
            int totalPages) {
    }

    public record SkuRequest(
            @NotBlank @Size(max = 80) String sellerSkuCode,
            @Size(max = 80) String barcode,
            @Size(max = 255) String variantAttributes) {
    }

    public record SkuResponse(
            UUID id,
            UUID productId,
            UUID tenantId,
            String sellerSkuCode,
            String barcode,
            String variantAttributes,
            CatalogStatus status,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record SkuPageResponse(
            List<SkuResponse> items,
            int page,
            int size,
            long totalItems,
            int totalPages) {
    }

    public record MappingRequest(
            @NotNull UUID channelConnectionId,
            @Size(max = 120) String externalProductId,
            @NotBlank @Size(max = 120) String externalSkuId) {
    }

    public record MappingUpdateRequest(
            @Size(max = 120) String externalProductId,
            @NotBlank @Size(max = 120) String externalSkuId,
            MappingStatus status) {
    }

    public record MappingResponse(
            UUID id,
            UUID tenantId,
            UUID skuId,
            UUID channelConnectionId,
            String externalProductId,
            String externalSkuId,
            MappingStatus status,
            Instant createdAt,
            Instant updatedAt) {
    }
}
