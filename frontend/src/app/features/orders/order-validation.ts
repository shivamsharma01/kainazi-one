import { CreateOrderItemForm } from './order.models';

export function createOrderFormError(value: {
  channelConnectionId: string;
  customerName: string;
  shippingLine1: string;
  shippingCity: string;
  shippingState: string;
  shippingPostalCode: string;
  shippingCountry: string;
  items: CreateOrderItemForm[];
}): string | null {
  if (!value.channelConnectionId) {
    return 'Choose a channel connection';
  }
  if (!value.customerName.trim()) {
    return 'Customer name is required';
  }
  if (!value.shippingLine1.trim() || !value.shippingCity.trim() || !value.shippingState.trim()) {
    return 'Shipping address is incomplete';
  }
  if (!value.shippingPostalCode.trim() || !value.shippingCountry.trim()) {
    return 'Shipping address is incomplete';
  }
  if (!value.items.length) {
    return 'Add at least one item';
  }
  for (const item of value.items) {
    if (!item.skuId || !item.warehouseId) {
      return 'Each item needs a SKU and warehouse';
    }
    const quantity = Number(item.quantity);
    if (!Number.isInteger(quantity) || quantity < 1) {
      return 'Item quantities must be whole numbers of at least 1';
    }
    const unitPrice = Number(item.unitPrice);
    if (!Number.isFinite(unitPrice) || unitPrice < 0) {
      return 'Unit price must be zero or greater';
    }
  }
  return null;
}

export function previewLineTotal(item: CreateOrderItemForm): number {
  const quantity = Number(item.quantity) || 0;
  const unitPrice = Number(item.unitPrice) || 0;
  const discount = Number(item.discount) || 0;
  const tax = Number(item.tax) || 0;
  return Math.round((unitPrice * quantity - discount + tax) * 100) / 100;
}
