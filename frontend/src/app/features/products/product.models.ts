export type CatalogStatus = 'ACTIVE' | 'ARCHIVED';
export type MappingStatus = 'ACTIVE' | 'INACTIVE';

export interface Product {
  id: string;
  tenantId: string;
  name: string;
  description: string | null;
  brand: string | null;
  status: CatalogStatus;
  createdAt: string;
  updatedAt: string;
}

export interface ProductPage {
  items: Product[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface Sku {
  id: string;
  productId: string;
  tenantId: string;
  sellerSkuCode: string;
  barcode: string | null;
  variantAttributes: string | null;
  status: CatalogStatus;
  createdAt: string;
  updatedAt: string;
}

export interface SkuPage {
  items: Sku[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface SkuMapping {
  id: string;
  tenantId: string;
  skuId: string;
  channelConnectionId: string;
  externalProductId: string | null;
  externalSkuId: string;
  status: MappingStatus;
  createdAt: string;
  updatedAt: string;
}

export interface ProductFormValue {
  name: string;
  description: string;
  brand: string;
}

export interface SkuFormValue {
  sellerSkuCode: string;
  barcode: string;
  variantAttributes: string;
}

export interface MappingFormValue {
  channelConnectionId: string;
  externalProductId: string;
  externalSkuId: string;
}
