import { createOrderFormError, createOrderFormErrors, firstInvalidField, previewLineTotal } from './order-validation';

describe('order-validation', () => {
  it('requires channel, customer, shipping and items', () => {
    expect(
      createOrderFormError({
        channelConnectionId: '',
        customerName: '',
        shippingLine1: '',
        shippingCity: '',
        shippingState: '',
        shippingPostalCode: '',
        shippingCountry: '',
        items: [],
      }),
    ).toBe('Choose a channel connection');
  });

  it('returns per-field errors and focuses the first invalid field key', () => {
    const errors = createOrderFormErrors({
      channelConnectionId: 'c1',
      customerName: '',
      shippingLine1: '1',
      shippingCity: 'Delhi',
      shippingState: 'Delhi',
      shippingPostalCode: '110001',
      shippingCountry: 'India',
      items: [{ skuId: 's1', warehouseId: 'w1', quantity: '0', unitPrice: '10', discount: '0', tax: '0' }],
    });
    expect(errors['customerName']).toBe('Customer name is required');
    expect(errors['items.0.quantity']).toContain('quantity must be a whole number');
    expect(firstInvalidField(errors)).toBe('customerName');
  });

  it('rejects non-positive item quantities', () => {
    expect(
      createOrderFormError({
        channelConnectionId: 'c1',
        customerName: 'Buyer',
        shippingLine1: '1',
        shippingCity: 'Delhi',
        shippingState: 'Delhi',
        shippingPostalCode: '110001',
        shippingCountry: 'India',
        items: [{ skuId: 's1', warehouseId: 'w1', quantity: '0', unitPrice: '10', discount: '0', tax: '0' }],
      }),
    ).toBe('Item 1: quantity must be a whole number of at least 1');
  });

  it('previews line totals', () => {
    expect(
      previewLineTotal({
        skuId: 's1',
        warehouseId: 'w1',
        quantity: '2',
        unitPrice: '10',
        discount: '1',
        tax: '0.5',
      }),
    ).toBe(19.5);
  });
});
