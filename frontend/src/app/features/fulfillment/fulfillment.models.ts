export type FulfillmentStatus =
  | 'CREATED'
  | 'PICKING'
  | 'PICKED'
  | 'PACKING'
  | 'PACKED'
  | 'DISPATCHED'
  | 'CANCELLED';

export type PickTaskStatus = 'PENDING' | 'IN_PROGRESS' | 'COMPLETED' | 'SHORT';
export type PackageStatus = 'OPEN' | 'PACKED' | 'DISPATCHED';

export interface FulfillmentItem {
  id: string;
  orderItemId: string;
  skuId: string;
  warehouseId: string;
  requestedQuantity: number;
  pickedQuantity: number;
  packedQuantity: number;
  dispatchedQuantity: number;
}

export interface PickTask {
  id: string;
  fulfillmentId: string;
  fulfillmentItemId: string;
  warehouseId: string;
  skuId: string;
  requestedQuantity: number;
  pickedQuantity: number;
  status: PickTaskStatus;
  assignedUserId: string | null;
  completedAt: string | null;
}

export interface PackageItem {
  id: string;
  fulfillmentItemId: string;
  quantity: number;
}

export interface FulfillmentPackage {
  id: string;
  fulfillmentId: string;
  packageReference: string;
  weightKg: number | null;
  lengthCm: number | null;
  widthCm: number | null;
  heightCm: number | null;
  status: PackageStatus;
  items: PackageItem[];
  createdAt: string;
  updatedAt: string;
}

export interface Shipment {
  id: string;
  fulfillmentId: string;
  packageId: string;
  shipmentReference: string;
  carrierName: string | null;
  trackingNumber: string | null;
  status: string;
  bookingStatus: string;
  courierConfigId: string | null;
  providerCode: string | null;
  providerBookingReference: string | null;
  bookedAt: string | null;
  bookingError: string | null;
  dispatchedAt: string;
  createdAt: string;
  updatedAt: string;
}

export interface FulfillmentSummary {
  id: string;
  orderId: string;
  orderNumber: string;
  fulfillmentNumber: string;
  status: FulfillmentStatus;
  requestedQuantity: number;
  pickedQuantity: number;
  packedQuantity: number;
  dispatchedQuantity: number;
  createdAt: string;
  updatedAt: string;
}

export interface FulfillmentPage {
  items: FulfillmentSummary[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface FulfillmentDetail {
  id: string;
  tenantId: string;
  orderId: string;
  orderNumber: string;
  fulfillmentNumber: string;
  status: FulfillmentStatus;
  items: FulfillmentItem[];
  pickTasks: PickTask[];
  packages: FulfillmentPackage[];
  shipments: Shipment[];
  createdAt: string;
  updatedAt: string;
}

export interface StatusHistoryEntry {
  id: string;
  previousStatus: FulfillmentStatus | null;
  newStatus: FulfillmentStatus;
  reason: string | null;
  performedByUserId: string;
  createdAt: string;
}
