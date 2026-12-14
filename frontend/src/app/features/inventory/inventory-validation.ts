import { AdjustFormValue, ReserveFormValue, StockMoveFormValue } from './inventory.models';

export type StockFieldErrors = Record<string, string>;

export function stockMoveFormErrors(value: StockMoveFormValue): StockFieldErrors {
  const errors: StockFieldErrors = {};
  if (!value.skuId) {
    errors['skuId'] = 'Choose a SKU';
  }
  if (!value.warehouseId) {
    errors['warehouseId'] = 'Choose a warehouse';
  }
  const quantity = Number(value.quantity);
  if (!Number.isInteger(quantity) || quantity < 1) {
    errors['quantity'] = 'Quantity must be a whole number of at least 1';
  }
  if (value.reason.trim().length > 500) {
    errors['reason'] = 'Reason must be 500 characters or fewer';
  }
  if (value.referenceId.trim().length > 120) {
    errors['referenceId'] = 'Reference must be 120 characters or fewer';
  }
  return errors;
}

export function adjustFormErrors(value: AdjustFormValue): StockFieldErrors {
  const errors = stockMoveFormErrors(value);
  if (!value.direction) {
    errors['direction'] = 'Choose an adjustment direction';
  }
  if (!value.reason.trim()) {
    errors['reason'] = 'Adjustment reason is required';
  }
  return errors;
}

export function stockMoveFormError(value: StockMoveFormValue): string | null {
  return Object.values(stockMoveFormErrors(value))[0] ?? null;
}

export function adjustFormError(value: AdjustFormValue): string | null {
  return Object.values(adjustFormErrors(value))[0] ?? null;
}

export function reserveFormError(value: ReserveFormValue): string | null {
  if (!value.skuId) {
    return 'Choose a SKU';
  }
  if (!value.warehouseId) {
    return 'Choose a warehouse';
  }
  const quantity = Number(value.quantity);
  if (!Number.isInteger(quantity) || quantity < 1) {
    return 'Quantity must be a whole number of at least 1';
  }
  if (!value.referenceId.trim()) {
    return 'Reservation reference is required';
  }
  if (value.referenceId.trim().length > 120) {
    return 'Reference must be 120 characters or fewer';
  }
  return null;
}

export function releaseFormError(value: Pick<ReserveFormValue, 'skuId' | 'warehouseId' | 'referenceId'>): string | null {
  if (!value.skuId) {
    return 'Choose a SKU';
  }
  if (!value.warehouseId) {
    return 'Choose a warehouse';
  }
  if (!value.referenceId.trim()) {
    return 'Reservation reference is required';
  }
  return null;
}
