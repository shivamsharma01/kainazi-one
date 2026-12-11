import { createOrderFormError, previewLineTotal } from './order-validation';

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
    ).toBe('Item quantities must be whole numbers of at least 1');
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
