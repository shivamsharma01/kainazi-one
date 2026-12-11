import { mappingFormError, productFormError, skuFormError } from './product-validation';

describe('product validation', () => {
  it('requires a product name', () => {
    expect(productFormError({ name: ' ', description: '', brand: '' })).toBe('Product name is required');
    expect(productFormError({ name: 'Black Cotton T-shirt', description: '', brand: '' })).toBeNull();
  });

  it('requires a seller SKU code', () => {
    expect(skuFormError({ sellerSkuCode: '', barcode: '', variantAttributes: '' })).toBe('Seller SKU code is required');
    expect(skuFormError({ sellerSkuCode: 'TSHIRT-BLK-M', barcode: '', variantAttributes: 'Size: M' })).toBeNull();
  });

  it('requires a channel connection and external SKU', () => {
    expect(mappingFormError({ channelConnectionId: '', externalProductId: '', externalSkuId: 'MN-1' })).toBe(
      'Choose a channel connection',
    );
    expect(
      mappingFormError({ channelConnectionId: '11111111-1111-1111-1111-111111111111', externalProductId: '', externalSkuId: '' }),
    ).toBe('External SKU id is required');
  });
});
