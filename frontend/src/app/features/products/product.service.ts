import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { MappingStatus, Product, ProductPage, Sku, SkuMapping, SkuPage } from './product.models';

@Injectable({ providedIn: 'root' })
export class ProductService {
  constructor(private readonly http: HttpClient) {}

  list(query: string, page = 0, size = 20): Promise<ProductPage> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (query.trim()) {
      params = params.set('q', query.trim());
    }
    return firstValueFrom(this.http.get<ProductPage>('/api/products', { params }));
  }

  get(id: string): Promise<Product> {
    return firstValueFrom(this.http.get<Product>(`/api/products/${id}`));
  }

  create(payload: { name: string; description?: string; brand?: string }): Promise<Product> {
    return firstValueFrom(this.http.post<Product>('/api/products', payload));
  }

  update(id: string, payload: { name: string; description?: string; brand?: string }): Promise<Product> {
    return firstValueFrom(this.http.put<Product>(`/api/products/${id}`, payload));
  }

  archive(id: string): Promise<Product> {
    return firstValueFrom(this.http.patch<Product>(`/api/products/${id}/archive`, {}));
  }

  listSkus(productId: string): Promise<Sku[]> {
    return firstValueFrom(this.http.get<Sku[]>(`/api/products/${productId}/skus`));
  }

  searchSkus(query: string, page = 0, size = 20): Promise<SkuPage> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (query.trim()) {
      params = params.set('q', query.trim());
    }
    return firstValueFrom(this.http.get<SkuPage>('/api/skus', { params }));
  }

  createSku(
    productId: string,
    payload: { sellerSkuCode: string; barcode?: string; variantAttributes?: string },
  ): Promise<Sku> {
    return firstValueFrom(this.http.post<Sku>(`/api/products/${productId}/skus`, payload));
  }

  getSku(id: string): Promise<Sku> {
    return firstValueFrom(this.http.get<Sku>(`/api/skus/${id}`));
  }

  updateSku(
    id: string,
    payload: { sellerSkuCode: string; barcode?: string; variantAttributes?: string },
  ): Promise<Sku> {
    return firstValueFrom(this.http.put<Sku>(`/api/skus/${id}`, payload));
  }

  archiveSku(id: string): Promise<Sku> {
    return firstValueFrom(this.http.patch<Sku>(`/api/skus/${id}/archive`, {}));
  }

  listMappings(skuId: string): Promise<SkuMapping[]> {
    return firstValueFrom(this.http.get<SkuMapping[]>(`/api/skus/${skuId}/mappings`));
  }

  createMapping(
    skuId: string,
    payload: { channelConnectionId: string; externalProductId?: string; externalSkuId: string },
  ): Promise<SkuMapping> {
    return firstValueFrom(this.http.post<SkuMapping>(`/api/skus/${skuId}/mappings`, payload));
  }

  updateMapping(
    id: string,
    payload: { externalProductId?: string; externalSkuId: string; status?: MappingStatus },
  ): Promise<SkuMapping> {
    return firstValueFrom(this.http.put<SkuMapping>(`/api/sku-mappings/${id}`, payload));
  }

  deleteMapping(id: string): Promise<void> {
    return firstValueFrom(this.http.delete<void>(`/api/sku-mappings/${id}`));
  }
}
