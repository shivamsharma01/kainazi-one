package com.kainazi.one.product;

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
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/api/products")
    public ProductDtos.ProductPageResponse listProducts(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return productService.listProducts(q, page, size);
    }

    @PostMapping("/api/products")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductDtos.ProductResponse createProduct(@Valid @RequestBody ProductDtos.ProductRequest request) {
        return productService.createProduct(request);
    }

    @GetMapping("/api/products/{id}")
    public ProductDtos.ProductResponse getProduct(@PathVariable UUID id) {
        return productService.getProduct(id);
    }

    @PutMapping("/api/products/{id}")
    public ProductDtos.ProductResponse updateProduct(
            @PathVariable UUID id, @Valid @RequestBody ProductDtos.ProductRequest request) {
        return productService.updateProduct(id, request);
    }

    @PatchMapping("/api/products/{id}/archive")
    public ProductDtos.ProductResponse archiveProduct(@PathVariable UUID id) {
        return productService.archiveProduct(id);
    }

    @GetMapping("/api/products/{productId}/skus")
    public List<ProductDtos.SkuResponse> listSkus(@PathVariable UUID productId) {
        return productService.listSkus(productId);
    }

    @PostMapping("/api/products/{productId}/skus")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductDtos.SkuResponse createSku(
            @PathVariable UUID productId, @Valid @RequestBody ProductDtos.SkuRequest request) {
        return productService.createSku(productId, request);
    }

    @GetMapping("/api/skus")
    public ProductDtos.SkuPageResponse searchSkus(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return productService.searchSkus(q, page, size);
    }

    @GetMapping("/api/skus/{id}")
    public ProductDtos.SkuResponse getSku(@PathVariable UUID id) {
        return productService.getSku(id);
    }

    @PutMapping("/api/skus/{id}")
    public ProductDtos.SkuResponse updateSku(
            @PathVariable UUID id, @Valid @RequestBody ProductDtos.SkuRequest request) {
        return productService.updateSku(id, request);
    }

    @PatchMapping("/api/skus/{id}/archive")
    public ProductDtos.SkuResponse archiveSku(@PathVariable UUID id) {
        return productService.archiveSku(id);
    }

    @GetMapping("/api/skus/{skuId}/mappings")
    public List<ProductDtos.MappingResponse> listMappings(@PathVariable UUID skuId) {
        return productService.listMappings(skuId);
    }

    @PostMapping("/api/skus/{skuId}/mappings")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductDtos.MappingResponse createMapping(
            @PathVariable UUID skuId, @Valid @RequestBody ProductDtos.MappingRequest request) {
        return productService.createMapping(skuId, request);
    }

    @PutMapping("/api/sku-mappings/{id}")
    public ProductDtos.MappingResponse updateMapping(
            @PathVariable UUID id, @Valid @RequestBody ProductDtos.MappingUpdateRequest request) {
        return productService.updateMapping(id, request);
    }

    @DeleteMapping("/api/sku-mappings/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMapping(@PathVariable UUID id) {
        productService.deleteMapping(id);
    }
}
