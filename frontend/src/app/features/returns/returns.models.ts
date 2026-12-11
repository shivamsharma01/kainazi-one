export type ReturnStatus =
  | 'REQUESTED'
  | 'APPROVED'
  | 'IN_TRANSIT'
  | 'RECEIVED'
  | 'INSPECTING'
  | 'COMPLETED'
  | 'REJECTED'
  | 'CANCELLED';

export type ReturnType = 'CUSTOMER_RETURN' | 'RTO';

export type ReturnDisposition =
  | 'RESTOCK'
  | 'DAMAGED'
  | 'DEFECTIVE'
  | 'MISSING_PARTS'
  | 'DISPOSE'
  | 'QUARANTINE';

export const RETURN_STATUSES: ReturnStatus[] = [
  'REQUESTED',
  'APPROVED',
  'IN_TRANSIT',
  'RECEIVED',
  'INSPECTING',
  'COMPLETED',
  'REJECTED',
  'CANCELLED',
];

export const RETURN_TYPES: ReturnType[] = ['CUSTOMER_RETURN', 'RTO'];

export const RETURN_DISPOSITIONS: ReturnDisposition[] = [
  'RESTOCK',
  'DAMAGED',
  'DEFECTIVE',
  'MISSING_PARTS',
  'DISPOSE',
  'QUARANTINE',
];

export interface ReturnItem {
  id: string;
  orderItemId: string;
  skuId: string;
  warehouseId: string;
  receivingWarehouseId: string | null;
  requestedQuantity: number;
  receivedQuantity: number;
  acceptedQuantity: number;
  rejectedQuantity: number;
  restockedQuantity: number;
  reason: string | null;
  inspectionNotes: string | null;
  disposition: ReturnDisposition | null;
  createdAt: string;
  updatedAt: string;
}

export interface ReturnInventoryMovement {
  id: string;
  tenantId: string;
  skuId: string;
  sellerSkuCode: string;
  warehouseId: string;
  warehouseCode: string;
  balanceId: string;
  movementType: string;
  quantity: number;
  onHandBefore: number;
  onHandAfter: number;
  reservedBefore: number;
  reservedAfter: number;
  reason: string | null;
  referenceId: string | null;
  performedByUserId: string;
  createdAt: string;
}

export interface ReturnSummary {
  id: string;
  orderId: string;
  orderNumber: string;
  returnNumber: string;
  returnType: ReturnType;
  status: ReturnStatus;
  reason: string;
  fulfillmentId: string | null;
  shipmentId: string | null;
  requestedQuantity: number;
  receivedQuantity: number;
  restockedQuantity: number;
  createdAt: string;
  updatedAt: string;
}

export interface ReturnPage {
  items: ReturnSummary[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface ReturnDetail {
  id: string;
  tenantId: string;
  orderId: string;
  orderNumber: string;
  returnNumber: string;
  returnType: ReturnType;
  status: ReturnStatus;
  reason: string;
  notes: string | null;
  fulfillmentId: string | null;
  shipmentId: string | null;
  items: ReturnItem[];
  inventoryMovements: ReturnInventoryMovement[];
  createdAt: string;
  updatedAt: string;
  receivedAt: string | null;
  completedAt: string | null;
}

export interface ReturnStatusHistoryEntry {
  id: string;
  previousStatus: ReturnStatus | null;
  newStatus: ReturnStatus;
  reason: string | null;
  performedByUserId: string;
  createdAt: string;
}

export interface EligibilityItem {
  orderItemId: string;
  skuId: string;
  warehouseId: string;
  orderedQuantity: number;
  dispatchedQuantity: number;
  alreadyReturnedQuantity: number;
  eligibleQuantity: number;
}

export interface Eligibility {
  orderId: string;
  orderNumber: string;
  items: EligibilityItem[];
}

export interface ReturnListFilters {
  q?: string;
  returnType?: ReturnType | '';
  status?: ReturnStatus | '';
  warehouseId?: string;
  fromDate?: string;
  toDate?: string;
}

export interface CreateReturnItemPayload {
  orderItemId: string;
  quantity: number;
  reason?: string;
}

export interface CreateCustomerReturnPayload {
  reason: string;
  notes?: string;
  fulfillmentId?: string;
  items: CreateReturnItemPayload[];
}

export interface CreateRtoPayload {
  reason: string;
  notes?: string;
  items?: CreateReturnItemPayload[];
}

export interface ReceiveItemPayload {
  returnItemId: string;
  receivedQuantity: number;
}

export interface ReceivePayload {
  receivingWarehouseId: string;
  items: ReceiveItemPayload[];
}

export interface InspectItemPayload {
  returnItemId: string;
  acceptedQuantity: number;
  rejectedQuantity: number;
  disposition: ReturnDisposition;
  restockQuantity: number;
  inspectionNotes?: string;
  receivingWarehouseId?: string;
}

export interface InspectPayload {
  items: InspectItemPayload[];
}
