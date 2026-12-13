package com.kainazi.one.product;

import com.kainazi.one.channel.ChannelConnectionService;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import com.kainazi.one.web.PageSorts;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    private final ProductRepository products;
    private final SkuRepository skus;
    private final ChannelSkuMappingRepository mappings;
    private final ChannelConnectionService channelConnections;

    public ProductService(
            ProductRepository products,
            SkuRepository skus,
            ChannelSkuMappingRepository mappings,
            ChannelConnectionService channelConnections) {
        this.products = products;
        this.skus = skus;
        this.mappings = mappings;
        this.channelConnections = channelConnections;
    }

    @Transactional(readOnly = true)
    public ProductDtos.ProductPageResponse listProducts(String query, int page, int size) {
        requirePage(page, size);
        UUID tenantId = TenantContext.tenantId();
        PageRequest pageable = PageRequest.of(page, size, PageSorts.desc("createdAt"));
        String name = normalizeQuery(query);
        Page<Product> result = name == null
                ? products.findByTenantId(tenantId, pageable)
                : products.findByTenantIdAndNameContainingIgnoreCase(tenantId, name, pageable);
        return new ProductDtos.ProductPageResponse(
                result.getContent().stream().map(this::toProduct).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ProductDtos.ProductResponse getProduct(UUID id) {
        return toProduct(requireProduct(id));
    }

    @Transactional
    public ProductDtos.ProductResponse createProduct(ProductDtos.ProductRequest request) {
        String name = requireText(request.name(), "Product name is required");
        Instant now = Instant.now();
        Product saved = products.save(new Product(
                UUID.randomUUID(),
                TenantContext.tenantId(),
                name,
                blankToNull(request.description()),
                blankToNull(request.brand()),
                CatalogStatus.ACTIVE,
                now,
                now));
        return toProduct(saved);
    }

    @Transactional
    public ProductDtos.ProductResponse updateProduct(UUID id, ProductDtos.ProductRequest request) {
        Product product = requireProduct(id);
        product.update(
                requireText(request.name(), "Product name is required"),
                blankToNull(request.description()),
                blankToNull(request.brand()),
                Instant.now());
        return toProduct(products.save(product));
    }

    @Transactional
    public ProductDtos.ProductResponse archiveProduct(UUID id) {
        Product product = requireProduct(id);
        Instant now = Instant.now();
        product.archive(now);
        Product saved = products.save(product);
        // F-50: archived products must not leave child SKUs orderable / reservable.
        List<Sku> childSkus = skus.findByProductIdAndTenantIdOrderBySellerSkuCodeAsc(saved.getId(), saved.getTenantId());
        for (Sku sku : childSkus) {
            if (sku.getStatus() != CatalogStatus.ARCHIVED) {
                sku.archive(now);
                skus.save(sku);
            }
        }
        return toProduct(saved);
    }

    @Transactional(readOnly = true)
    public List<ProductDtos.SkuResponse> listSkus(UUID productId) {
        requireProduct(productId);
        return skus.findByProductIdAndTenantIdOrderBySellerSkuCodeAsc(productId, TenantContext.tenantId()).stream()
                .map(this::toSku)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProductDtos.SkuPageResponse searchSkus(String query, int page, int size) {
        requirePage(page, size);
        String code = normalizeQuery(query);
        if (code == null) {
            code = "";
        }
        Page<Sku> result = skus.findByTenantIdAndSellerSkuCodeContainingIgnoreCase(
                TenantContext.tenantId(),
                code,
                PageRequest.of(page, size, PageSorts.asc("sellerSkuCode")));
        return new ProductDtos.SkuPageResponse(
                result.getContent().stream().map(this::toSku).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    @Transactional
    public ProductDtos.SkuResponse createSku(UUID productId, ProductDtos.SkuRequest request) {
        Product product = requireProduct(productId);
        if (product.getStatus() == CatalogStatus.ARCHIVED) {
            throw new ApiException(400, "Archived products cannot receive new SKUs");
        }
        String code = requireText(request.sellerSkuCode(), "Seller SKU code is required");
        if (skus.existsByTenantIdAndSellerSkuCode(product.getTenantId(), code)) {
            throw new ApiException(409, "That seller SKU code is already used");
        }
        Instant now = Instant.now();
        Sku saved = skus.save(new Sku(
                UUID.randomUUID(),
                product.getId(),
                product.getTenantId(),
                code,
                blankToNull(request.barcode()),
                blankToNull(request.variantAttributes()),
                CatalogStatus.ACTIVE,
                now,
                now));
        return toSku(saved);
    }

    @Transactional(readOnly = true)
    public ProductDtos.SkuResponse getSku(UUID id) {
        return toSku(requireSku(id));
    }

    /**
     * Eligibility for new operational work (orders, reservations, stock-in/out/adjust, fulfillment
     * ensure-reserve). A SKU is eligible only when both the SKU and its parent product are
     * {@link CatalogStatus#ACTIVE}. Return restock and write-off use {@link #getSku} instead.
     */
    @Transactional(readOnly = true)
    public ProductDtos.SkuResponse requireActiveSku(UUID id) {
        Sku sku = requireSku(id);
        if (sku.getStatus() == CatalogStatus.ARCHIVED) {
            throw new ApiException(400, "Archived SKUs cannot receive stock operations");
        }
        Product product = requireProduct(sku.getProductId());
        if (product.getStatus() == CatalogStatus.ARCHIVED) {
            throw new ApiException(400, "SKUs of archived products cannot receive stock operations");
        }
        return toSku(sku);
    }

    @Transactional
    public ProductDtos.SkuResponse updateSku(UUID id, ProductDtos.SkuRequest request) {
        Sku sku = requireSku(id);
        String code = requireText(request.sellerSkuCode(), "Seller SKU code is required");
        if (skus.existsByTenantIdAndSellerSkuCodeAndIdNot(sku.getTenantId(), code, sku.getId())) {
            throw new ApiException(409, "That seller SKU code is already used");
        }
        sku.update(code, blankToNull(request.barcode()), blankToNull(request.variantAttributes()), Instant.now());
        return toSku(skus.save(sku));
    }

    @Transactional
    public ProductDtos.SkuResponse archiveSku(UUID id) {
        Sku sku = requireSku(id);
        sku.archive(Instant.now());
        return toSku(skus.save(sku));
    }

    @Transactional(readOnly = true)
    public List<ProductDtos.MappingResponse> listMappings(UUID skuId) {
        requireSku(skuId);
        return mappings.findBySkuIdAndTenantIdOrderByCreatedAtAsc(skuId, TenantContext.tenantId()).stream()
                .map(this::toMapping)
                .toList();
    }

    @Transactional(readOnly = true)
    public UUID resolveSkuIdByExternal(UUID channelConnectionId, String externalSkuId) {
        if (externalSkuId == null || externalSkuId.isBlank()) {
            throw new ApiException(422, "External SKU id is required");
        }
        return mappings
                .findByTenantIdAndChannelConnectionIdAndExternalSkuIdAndStatus(
                        TenantContext.tenantId(),
                        channelConnectionId,
                        externalSkuId.trim(),
                        MappingStatus.ACTIVE)
                .map(ChannelSkuMapping::getSkuId)
                .orElseThrow(() -> new ApiException(
                        422, "No ACTIVE channel SKU mapping for external SKU " + externalSkuId.trim()));
    }

    @Transactional
    public ProductDtos.MappingResponse createMapping(UUID skuId, ProductDtos.MappingRequest request) {
        Sku sku = requireSku(skuId);
        if (sku.getStatus() == CatalogStatus.ARCHIVED) {
            throw new ApiException(400, "Archived SKUs cannot receive new mappings");
        }
        if (request.channelConnectionId() == null) {
            throw new ApiException(400, "Channel connection is required");
        }
        channelConnections.requireOwnedConnection(request.channelConnectionId());
        String externalSkuId = requireText(request.externalSkuId(), "External SKU id is required");
        if (mappings.existsByChannelConnectionIdAndExternalSkuId(request.channelConnectionId(), externalSkuId)) {
            throw new ApiException(409, "That external SKU is already mapped on this channel connection");
        }
        Instant now = Instant.now();
        ChannelSkuMapping saved = mappings.save(new ChannelSkuMapping(
                UUID.randomUUID(),
                sku.getTenantId(),
                sku.getId(),
                request.channelConnectionId(),
                blankToNull(request.externalProductId()),
                externalSkuId,
                MappingStatus.ACTIVE,
                now,
                now));
        return toMapping(saved);
    }

    @Transactional
    public ProductDtos.MappingResponse updateMapping(UUID id, ProductDtos.MappingUpdateRequest request) {
        ChannelSkuMapping mapping = requireMapping(id);
        String externalSkuId = requireText(request.externalSkuId(), "External SKU id is required");
        if (mappings.existsByChannelConnectionIdAndExternalSkuIdAndIdNot(
                mapping.getChannelConnectionId(), externalSkuId, mapping.getId())) {
            throw new ApiException(409, "That external SKU is already mapped on this channel connection");
        }
        MappingStatus status = request.status() == null ? mapping.getStatus() : request.status();
        mapping.update(blankToNull(request.externalProductId()), externalSkuId, status, Instant.now());
        return toMapping(mappings.save(mapping));
    }

    @Transactional
    public void deleteMapping(UUID id) {
        mappings.delete(requireMapping(id));
    }

    private Product requireProduct(UUID id) {
        return products.findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Product not found"));
    }

    private Sku requireSku(UUID id) {
        return skus.findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "SKU not found"));
    }

    private ChannelSkuMapping requireMapping(UUID id) {
        return mappings.findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "SKU mapping not found"));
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

    private ProductDtos.ProductResponse toProduct(Product product) {
        return new ProductDtos.ProductResponse(
                product.getId(),
                product.getTenantId(),
                product.getName(),
                product.getDescription(),
                product.getBrand(),
                product.getStatus(),
                product.getCreatedAt(),
                product.getUpdatedAt());
    }

    private ProductDtos.SkuResponse toSku(Sku sku) {
        return new ProductDtos.SkuResponse(
                sku.getId(),
                sku.getProductId(),
                sku.getTenantId(),
                sku.getSellerSkuCode(),
                sku.getBarcode(),
                sku.getVariantAttributes(),
                sku.getStatus(),
                sku.getCreatedAt(),
                sku.getUpdatedAt());
    }

    private ProductDtos.MappingResponse toMapping(ChannelSkuMapping mapping) {
        return new ProductDtos.MappingResponse(
                mapping.getId(),
                mapping.getTenantId(),
                mapping.getSkuId(),
                mapping.getChannelConnectionId(),
                mapping.getExternalProductId(),
                mapping.getExternalSkuId(),
                mapping.getStatus(),
                mapping.getCreatedAt(),
                mapping.getUpdatedAt());
    }
}
