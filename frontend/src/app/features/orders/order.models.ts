export type OrderStatus =
  | 'NEW'
  | 'ON_HOLD'
  | 'CONFIRMED'
  | 'PROCESSING'
  | 'PARTIALLY_FULFILLED'
  | 'FULFILLED'
  | 'CANCELLED';
export type OrderSource = 'MANUAL' | 'CHANNEL';
export type OrderBulkAction = 'CONFIRM' | 'HOLD' | 'CANCEL';

export interface Address {
  line1: string;
  line2: string | null;
  city: string;
  state: string;
  postalCode: string;
  country: string;
}

export interface OrderItem {
  id: string;
  skuId: string;
  warehouseId: string;
  sellerSkuCode: string;
  productName: string;
  quantity: number;
  unitPrice: number;
  discount: number;
  tax: number;
  lineTotal: number;
  createdAt: string;
}

export interface ReservationSummary {
  skuId: string;
  warehouseId: string;
  quantity: number;
  status: string;
}

export interface OrderSummary {
  id: string;
  channelConnectionId: string;
  channelDisplayName: string;
  externalOrderId: string | null;
  internalOrderNumber: string;
  orderSource: OrderSource;
  status: OrderStatus;
  orderDate: string;
  customerName: string;
  currency: string;
  totalAmount: number;
  itemCount: number;
  createdAt: string;
  updatedAt: string;
}

export interface OrderPage {
  items: OrderSummary[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface OrderDetail {
  id: string;
  tenantId: string;
  channelConnectionId: string;
  channelDisplayName: string;
  externalOrderId: string | null;
  internalOrderNumber: string;
  orderSource: OrderSource;
  status: OrderStatus;
  orderDate: string;
  customerName: string;
  customerEmail: string | null;
  customerPhone: string | null;
  shippingAddress: Address;
  billingAddress: Address | null;
  currency: string;
  subtotal: number;
  discountAmount: number;
  taxAmount: number;
  shippingAmount: number;
  totalAmount: number;
  notes: string | null;
  items: OrderItem[];
  reservations: ReservationSummary[];
  createdAt: string;
  updatedAt: string;
}

export interface StatusHistoryEntry {
  id: string;
  previousStatus: OrderStatus | null;
  newStatus: OrderStatus;
  reason: string | null;
  performedByUserId: string;
  createdAt: string;
}

export interface BulkActionItemResult {
  orderId: string;
  success: boolean;
  message: string;
  status: OrderStatus | null;
}

export interface BulkActionResponse {
  results: BulkActionItemResult[];
}

export interface CreateOrderItemForm {
  skuId: string;
  warehouseId: string;
  quantity: string;
  unitPrice: string;
  discount: string;
  tax: string;
}
