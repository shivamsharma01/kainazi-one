import { CreateOrderItemForm } from './order.models';

export type OrderFormFieldErrors = Record<string, string>;

export function createOrderFormErrors(value: {
  channelConnectionId: string;
  customerName: string;
  shippingLine1: string;
  shippingCity: string;
  shippingState: string;
  shippingPostalCode: string;
  shippingCountry: string;
  items: CreateOrderItemForm[];
}): OrderFormFieldErrors {
  const errors: OrderFormFieldErrors = {};
  if (!value.channelConnectionId) {
    errors['channelConnectionId'] = 'Choose a channel connection';
  }
  if (!value.customerName.trim()) {
    errors['customerName'] = 'Customer name is required';
  }
  if (!value.shippingLine1.trim()) {
    errors['shippingLine1'] = 'Shipping line 1 is required';
  }
  if (!value.shippingCity.trim()) {
    errors['shippingCity'] = 'City is required';
  }
  if (!value.shippingState.trim()) {
    errors['shippingState'] = 'State is required';
  }
  if (!value.shippingPostalCode.trim()) {
    errors['shippingPostalCode'] = 'Postal code is required';
  }
  if (!value.shippingCountry.trim()) {
    errors['shippingCountry'] = 'Country is required';
  }
  if (!value.items.length) {
    errors['items'] = 'Add at least one item';
  }
  value.items.forEach((item, index) => {
    if (!item.skuId) {
      errors[`items.${index}.skuId`] = `Item ${index + 1}: choose a SKU`;
    }
    if (!item.warehouseId) {
      errors[`items.${index}.warehouseId`] = `Item ${index + 1}: choose a warehouse`;
    }
    const quantity = Number(item.quantity);
    if (!Number.isInteger(quantity) || quantity < 1) {
      errors[`items.${index}.quantity`] = `Item ${index + 1}: quantity must be a whole number of at least 1`;
    }
    const unitPrice = Number(item.unitPrice);
    if (!Number.isFinite(unitPrice) || unitPrice < 0) {
      errors[`items.${index}.unitPrice`] = `Item ${index + 1}: unit price must be zero or greater`;
    }
  });
  return errors;
}

/** First field error message, for summary banners and legacy callers. */
export function createOrderFormError(value: Parameters<typeof createOrderFormErrors>[0]): string | null {
  const errors = createOrderFormErrors(value);
  const first = Object.values(errors)[0];
  return first ?? null;
}

export function firstInvalidField(errors: OrderFormFieldErrors): string | null {
  return Object.keys(errors)[0] ?? null;
}

export function previewLineTotal(item: CreateOrderItemForm): number {
  const quantity = Number(item.quantity) || 0;
  const unitPrice = Number(item.unitPrice) || 0;
  const discount = Number(item.discount) || 0;
  const tax = Number(item.tax) || 0;
  return Math.round((unitPrice * quantity - discount + tax) * 100) / 100;
}
