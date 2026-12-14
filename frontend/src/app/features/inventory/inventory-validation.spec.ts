import {
  adjustFormError,
  adjustFormErrors,
  releaseFormError,
  reserveFormError,
  stockMoveFormError,
  stockMoveFormErrors,
} from './inventory-validation';

describe('inventory-validation', () => {
  it('requires sku, warehouse and positive quantity for stock moves', () => {
    expect(
      stockMoveFormError({
        skuId: '',
        warehouseId: '',
        quantity: '0',
        reason: '',
        referenceId: '',
      }),
    ).toBe('Choose a SKU');
    expect(
      stockMoveFormError({
        skuId: 'sku-1',
        warehouseId: '',
        quantity: '1',
        reason: '',
        referenceId: '',
      }),
    ).toBe('Choose a warehouse');
    expect(
      stockMoveFormError({
        skuId: 'sku-1',
        warehouseId: 'wh-1',
        quantity: '0',
        reason: '',
        referenceId: '',
      }),
    ).toBe('Quantity must be a whole number of at least 1');
  });

  it('returns field-level stock move errors', () => {
    expect(
      stockMoveFormErrors({
        skuId: '',
        warehouseId: '',
        quantity: '0',
        reason: '',
        referenceId: '',
      }),
    ).toEqual({
      skuId: 'Choose a SKU',
      warehouseId: 'Choose a warehouse',
      quantity: 'Quantity must be a whole number of at least 1',
    });
  });

  it('requires direction and reason for adjustments', () => {
    expect(
      adjustFormError({
        skuId: 'sku-1',
        warehouseId: 'wh-1',
        quantity: '2',
        reason: '',
        referenceId: '',
        direction: '',
      }),
    ).toBe('Choose an adjustment direction');
    expect(
      adjustFormError({
        skuId: 'sku-1',
        warehouseId: 'wh-1',
        quantity: '2',
        reason: '',
        referenceId: '',
        direction: 'ADJUSTMENT_IN',
      }),
    ).toBe('Adjustment reason is required');
    expect(
      adjustFormErrors({
        skuId: 'sku-1',
        warehouseId: 'wh-1',
        quantity: '2',
        reason: '',
        referenceId: '',
        direction: '',
      })['direction'],
    ).toBe('Choose an adjustment direction');
  });

  it('validates reserve and release reference requirements', () => {
    expect(
      reserveFormError({
        skuId: 'sku-1',
        warehouseId: 'wh-1',
        quantity: '1',
        referenceId: '',
        reason: '',
      }),
    ).toBe('Reservation reference is required');
    expect(
      releaseFormError({
        skuId: 'sku-1',
        warehouseId: 'wh-1',
        referenceId: '',
      }),
    ).toBe('Reservation reference is required');
  });
});
