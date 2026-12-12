export type OrderStatus =
  | 'NEW'
  | 'ON_HOLD'
  | 'CONFIRMED'
  | 'PROCESSING'
  | 'PARTIALLY_FULFILLED'
  | 'FULFILLED'
  | 'CANCELLED';
export type OrderSource = 'MANUAL' | 'CHANNEL';
export type OrderBulkAction =
  | 'CONFIRM'
  | 'HOLD'
  | 'RELEASE_HOLD'
  | 'MOVE_TO_PROCESSING'
  | 'CANCEL'
  | 'ASSIGN_WAREHOUSE'
  | 'ADD_TO_BATCH'
  | 'EXPORT';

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
  externalLineId: string | null;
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
  channelType: string | null;
  externalOrderId: string | null;
  internalOrderNumber: string;
  orderSource: OrderSource;
  status: OrderStatus;
  orderDate: string;
  customerName: string;
  currency: string;
  totalAmount: number;
  itemCount: number;
  warehouseId: string | null;
  warehouseName: string | null;
  fulfillmentStatus: string | null;
  slaDeadline: string | null;
  slaState: string | null;
  exceptionOpen: boolean;
  batchId: string | null;
  batchNumber: string | null;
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
  slaDeadline: string | null;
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
  eligible?: boolean;
  message: string;
  status: OrderStatus | null;
  exportLine?: string | null;
}

export interface BulkActionResponse {
  results: BulkActionItemResult[];
  exportCsv?: string | null;
}

export interface BulkPreviewItem {
  orderId: string;
  eligible: boolean;
  reason: string;
  status: OrderStatus | null;
}

export interface BulkPreviewResponse {
  items: BulkPreviewItem[];
  eligibleCount: number;
  ineligibleCount: number;
}

export interface CreateOrderItemForm {
  skuId: string;
  warehouseId: string;
  quantity: string;
  unitPrice: string;
  discount: string;
  tax: string;
}

export interface ActivityEvent {
  id: string;
  orderId: string | null;
  eventType: string;
  actorUserId: string | null;
  metadataJson: string | null;
  createdAt: string;
}

export interface OpsOrderDetail {
  order: OrderDetail;
  timeline: ActivityEvent[];
  openExceptions: OrderException[];
  batchId: string | null;
  batchNumber: string | null;
  fulfillmentStatus: string | null;
}

export type BatchStatus = 'OPEN' | 'PROCESSING' | 'COMPLETED' | 'CANCELLED';
export type ExceptionStatus = 'OPEN' | 'RESOLVED';

export interface BatchSummary {
  id: string;
  batchNumber: string;
  warehouseId: string;
  warehouseName: string | null;
  status: BatchStatus;
  createdByUserId: string;
  orderCount: number;
  createdAt: string;
  updatedAt: string;
  completedAt: string | null;
}

export interface BatchPage {
  items: BatchSummary[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface BatchMember {
  orderId: string;
  internalOrderNumber: string;
  externalOrderId: string | null;
  status: string;
  addedAt: string;
}

export interface BatchDetail {
  batch: BatchSummary;
  orders: BatchMember[];
}

export interface PicklistLine {
  skuId: string;
  sellerSkuCode: string;
  productName: string;
  totalQuantity: number;
  orderCount: number;
  orderReferences: string[];
  pickStatus: string;
}

export interface Picklist {
  batchId: string;
  batchNumber: string;
  warehouseId: string;
  warehouseName: string | null;
  lines: PicklistLine[];
}

export interface OrderException {
  id: string;
  orderId: string | null;
  channelConnectionId: string | null;
  exceptionType: string;
  description: string;
  sourceReference: string | null;
  status: ExceptionStatus;
  createdAt: string;
  updatedAt: string;
  resolvedAt: string | null;
  resolvedByUserId: string | null;
}

export interface WorkQueueItem {
  key: string;
  label: string;
  count: number;
  href: string;
  nextAction: string;
}

export interface WorkQueuesResponse {
  queues: WorkQueueItem[];
}

export interface ExceptionPage {
  items: OrderException[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}
