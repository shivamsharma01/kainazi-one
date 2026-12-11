import { MappingFormValue, ProductFormValue, SkuFormValue } from './product.models';

export function productFormError(value: ProductFormValue): string | null {
  if (!value.name.trim()) {
    return 'Product name is required';
  }
  if (value.name.trim().length > 160) {
    return 'Product name must be 160 characters or fewer';
  }
  if (value.description.trim().length > 1000) {
    return 'Description must be 1000 characters or fewer';
  }
  if (value.brand.trim().length > 120) {
    return 'Brand must be 120 characters or fewer';
  }
  return null;
}

export function skuFormError(value: SkuFormValue): string | null {
  if (!value.sellerSkuCode.trim()) {
    return 'Seller SKU code is required';
  }
  if (value.sellerSkuCode.trim().length > 80) {
    return 'Seller SKU code must be 80 characters or fewer';
  }
  if (value.barcode.trim().length > 80) {
    return 'Barcode must be 80 characters or fewer';
  }
  if (value.variantAttributes.trim().length > 255) {
    return 'Variant attributes must be 255 characters or fewer';
  }
  return null;
}

export function mappingFormError(value: MappingFormValue): string | null {
  if (!value.channelConnectionId) {
    return 'Choose a channel connection';
  }
  if (!value.externalSkuId.trim()) {
    return 'External SKU id is required';
  }
  if (value.externalSkuId.trim().length > 120) {
    return 'External SKU id must be 120 characters or fewer';
  }
  if (value.externalProductId.trim().length > 120) {
    return 'External product id must be 120 characters or fewer';
  }
  return null;
}
