package com.kainazi.one.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.kainazi.one.channel.ChannelConnectionService;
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
class ProductServiceTest {

    @Mock
    private ProductRepository products;

    @Mock
    private SkuRepository skus;

    @Mock
    private ChannelSkuMappingRepository mappings;

    @Mock
    private ChannelConnectionService channelConnections;

    private ProductService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ProductService(products, skus, mappings, channelConnections);
        TenantContext.set(new TenantContext.TenantPrincipal(userId, tenantId, "OWNER", "owner@example.com"));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void createsProductForCurrentTenant() {
        when(products.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProductDtos.ProductResponse created = service.createProduct(
                new ProductDtos.ProductRequest(" Black Cotton T-shirt ", " Soft cotton ", " North "));

        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(products).save(captor.capture());
        assertEquals(tenantId, captor.getValue().getTenantId());
        assertEquals("Black Cotton T-shirt", created.name());
        assertEquals("Soft cotton", created.description());
        assertEquals("North", created.brand());
        assertEquals(CatalogStatus.ACTIVE, created.status());
    }

    @Test
    void rejectsBlankProductName() {
        ApiException ex = assertThrows(
                ApiException.class, () -> service.createProduct(new ProductDtos.ProductRequest("  ", null, null)));
        assertEquals(400, ex.getStatus());
        verify(products, never()).save(any());
    }

    @Test
    void updatesAndArchivesProduct() {
        Product existing = product(CatalogStatus.ACTIVE);
        when(products.findByIdAndTenantId(existing.getId(), tenantId)).thenReturn(Optional.of(existing));
        when(products.save(existing)).thenReturn(existing);
        when(skus.findByProductIdAndTenantIdOrderBySellerSkuCodeAsc(existing.getId(), tenantId))
                .thenReturn(java.util.List.of());

        ProductDtos.ProductResponse updated = service.updateProduct(
                existing.getId(), new ProductDtos.ProductRequest("Navy Tee", "Updated", "North"));
        assertEquals("Navy Tee", updated.name());
        assertEquals("Updated", updated.description());

        ProductDtos.ProductResponse archived = service.archiveProduct(existing.getId());
        assertEquals(CatalogStatus.ARCHIVED, archived.status());
    }

    @Test
    void createsSkuForOwnedProduct() {
        Product product = product(CatalogStatus.ACTIVE);
        when(products.findByIdAndTenantId(product.getId(), tenantId)).thenReturn(Optional.of(product));
        when(skus.existsByTenantIdAndSellerSkuCode(tenantId, "TSHIRT-BLK-M")).thenReturn(false);
        when(skus.save(any(Sku.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProductDtos.SkuResponse created = service.createSku(
                product.getId(), new ProductDtos.SkuRequest(" TSHIRT-BLK-M ", " 8901 ", " Size: M "));

        assertEquals(product.getId(), created.productId());
        assertEquals(tenantId, created.tenantId());
        assertEquals("TSHIRT-BLK-M", created.sellerSkuCode());
        assertEquals("8901", created.barcode());
        assertEquals("Size: M", created.variantAttributes());
        assertEquals(CatalogStatus.ACTIVE, created.status());
    }

    @Test
    void rejectsBlankSellerSkuCode() {
        Product product = product(CatalogStatus.ACTIVE);
        when(products.findByIdAndTenantId(product.getId(), tenantId)).thenReturn(Optional.of(product));

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.createSku(product.getId(), new ProductDtos.SkuRequest(" ", null, null)));
        assertEquals(400, ex.getStatus());
        verify(skus, never()).save(any());
    }

    @Test
    void rejectsDuplicateSellerSkuCode() {
        Product product = product(CatalogStatus.ACTIVE);
        when(products.findByIdAndTenantId(product.getId(), tenantId)).thenReturn(Optional.of(product));
        when(skus.existsByTenantIdAndSellerSkuCode(tenantId, "TSHIRT-BLK-M")).thenReturn(true);

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.createSku(product.getId(), new ProductDtos.SkuRequest("TSHIRT-BLK-M", null, null)));
        assertEquals(409, ex.getStatus());
        verify(skus, never()).save(any());
    }

    @Test
    void rejectsSkuOnArchivedProduct() {
        Product product = product(CatalogStatus.ARCHIVED);
        when(products.findByIdAndTenantId(product.getId(), tenantId)).thenReturn(Optional.of(product));

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.createSku(product.getId(), new ProductDtos.SkuRequest("TSHIRT-BLK-S", null, null)));
        assertEquals(400, ex.getStatus());
    }

    @Test
    void requireActiveSkuRejectsArchivedSkuAndArchivedParentProduct() {
        Sku archivedSku = sku(CatalogStatus.ARCHIVED);
        when(skus.findByIdAndTenantId(archivedSku.getId(), tenantId)).thenReturn(Optional.of(archivedSku));
        ApiException archived = assertThrows(ApiException.class, () -> service.requireActiveSku(archivedSku.getId()));
        assertEquals(400, archived.getStatus());

        Sku activeSku = sku(CatalogStatus.ACTIVE);
        Product archivedProduct = product(CatalogStatus.ARCHIVED);
        // Force product id match for parent check.
        when(skus.findByIdAndTenantId(activeSku.getId(), tenantId)).thenReturn(Optional.of(activeSku));
        when(products.findByIdAndTenantId(activeSku.getProductId(), tenantId)).thenReturn(Optional.of(archivedProduct));
        ApiException parent = assertThrows(ApiException.class, () -> service.requireActiveSku(activeSku.getId()));
        assertEquals(400, parent.getStatus());
    }

    @Test
    void archiveProductCascadesToActiveSkus() {
        Product existing = product(CatalogStatus.ACTIVE);
        Sku child = sku(CatalogStatus.ACTIVE);
        when(products.findByIdAndTenantId(existing.getId(), tenantId)).thenReturn(Optional.of(existing));
        when(products.save(existing)).thenReturn(existing);
        when(skus.findByProductIdAndTenantIdOrderBySellerSkuCodeAsc(existing.getId(), tenantId))
                .thenReturn(java.util.List.of(child));
        when(skus.save(child)).thenReturn(child);

        ProductDtos.ProductResponse archived = service.archiveProduct(existing.getId());
        assertEquals(CatalogStatus.ARCHIVED, archived.status());
        assertEquals(CatalogStatus.ARCHIVED, child.getStatus());
        verify(skus).save(child);
    }

    @Test
    void rejectsSkuForMissingProduct() {
        UUID productId = UUID.randomUUID();
        when(products.findByIdAndTenantId(productId, tenantId)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.createSku(productId, new ProductDtos.SkuRequest("TSHIRT-BLK-S", null, null)));
        assertEquals(404, ex.getStatus());
    }

    @Test
    void createsChannelMapping() {
        Sku sku = sku(CatalogStatus.ACTIVE);
        UUID connectionId = UUID.randomUUID();
        when(skus.findByIdAndTenantId(sku.getId(), tenantId)).thenReturn(Optional.of(sku));
        when(mappings.existsByChannelConnectionIdAndExternalSkuId(connectionId, "MN-12345")).thenReturn(false);
        when(mappings.save(any(ChannelSkuMapping.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProductDtos.MappingResponse created = service.createMapping(
                sku.getId(), new ProductDtos.MappingRequest(connectionId, " MN-PROD ", " MN-12345 "));

        verify(channelConnections).requireOwnedConnection(connectionId);
        assertEquals(sku.getId(), created.skuId());
        assertEquals(connectionId, created.channelConnectionId());
        assertEquals("MN-PROD", created.externalProductId());
        assertEquals("MN-12345", created.externalSkuId());
        assertEquals(MappingStatus.ACTIVE, created.status());
    }

    @Test
    void rejectsDuplicateExternalSku() {
        Sku sku = sku(CatalogStatus.ACTIVE);
        UUID connectionId = UUID.randomUUID();
        when(skus.findByIdAndTenantId(sku.getId(), tenantId)).thenReturn(Optional.of(sku));
        when(mappings.existsByChannelConnectionIdAndExternalSkuId(connectionId, "MN-12345")).thenReturn(true);

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.createMapping(sku.getId(), new ProductDtos.MappingRequest(connectionId, null, "MN-12345")));
        assertEquals(409, ex.getStatus());
        verify(mappings, never()).save(any());
    }

    @Test
    void rejectsBlankExternalSku() {
        Sku sku = sku(CatalogStatus.ACTIVE);
        UUID connectionId = UUID.randomUUID();
        when(skus.findByIdAndTenantId(sku.getId(), tenantId)).thenReturn(Optional.of(sku));

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.createMapping(sku.getId(), new ProductDtos.MappingRequest(connectionId, null, " ")));
        assertEquals(400, ex.getStatus());
        verify(mappings, never()).save(any());
    }

    @Test
    void rejectsMappingToUnownedChannelConnection() {
        Sku sku = sku(CatalogStatus.ACTIVE);
        UUID connectionId = UUID.randomUUID();
        when(skus.findByIdAndTenantId(sku.getId(), tenantId)).thenReturn(Optional.of(sku));
        org.mockito.Mockito.doThrow(new ApiException(404, "Channel connection not found"))
                .when(channelConnections)
                .requireOwnedConnection(connectionId);

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.createMapping(sku.getId(), new ProductDtos.MappingRequest(connectionId, null, "MN-1")));
        assertEquals(404, ex.getStatus());
        verify(mappings, never()).save(any());
    }

    @Test
    void rejectsMappingOnArchivedSku() {
        Sku sku = sku(CatalogStatus.ARCHIVED);
        when(skus.findByIdAndTenantId(sku.getId(), tenantId)).thenReturn(Optional.of(sku));

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.createMapping(
                        sku.getId(), new ProductDtos.MappingRequest(UUID.randomUUID(), null, "MN-1")));
        assertEquals(400, ex.getStatus());
    }

    @Test
    void hidesProductsFromAnotherTenant() {
        UUID id = UUID.randomUUID();
        when(products.findByIdAndTenantId(id, tenantId)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class, () -> service.getProduct(id));
        assertEquals(404, ex.getStatus());
    }

    private Product product(CatalogStatus status) {
        Instant now = Instant.now();
        return new Product(UUID.randomUUID(), tenantId, "Black Cotton T-shirt", null, null, status, now, now);
    }

    private Sku sku(CatalogStatus status) {
        Instant now = Instant.now();
        return new Sku(UUID.randomUUID(), UUID.randomUUID(), tenantId, "TSHIRT-BLK-M", null, null, status, now, now);
    }
}
