export type InventoryMovementType =
  | 'OPENING_STOCK'
  | 'STOCK_IN'
  | 'STOCK_OUT'
  | 'ADJUSTMENT_IN'
  | 'ADJUSTMENT_OUT'
  | 'RESERVATION'
  | 'RESERVATION_RELEASE'
  | 'ORDER_DEDUCTION';

export type ReservationStatus = 'ACTIVE' | 'RELEASED';

export interface InventoryBalance {
  id: string;
  tenantId: string;
  skuId: string;
  sellerSkuCode: string;
  warehouseId: string;
  warehouseCode: string;
  warehouseName: string;
  onHandQuantity: number;
  reservedQuantity: number;
  availableQuantity: number;
  createdAt: string;
  updatedAt: string;
}

export interface InventoryBalancePage {
  items: InventoryBalance[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface InventoryMovement {
  id: string;
  tenantId: string;
  skuId: string;
  sellerSkuCode: string;
  warehouseId: string;
  warehouseCode: string;
  balanceId: string;
  movementType: InventoryMovementType;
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

export interface InventoryMovementPage {
  items: InventoryMovement[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface InventoryReservation {
  id: string;
  tenantId: string;
  skuId: string;
  warehouseId: string;
  balanceId: string;
  referenceId: string;
  quantity: number;
  status: ReservationStatus;
  createdAt: string;
  updatedAt: string;
}

export interface StockMoveFormValue {
  skuId: string;
  warehouseId: string;
  quantity: string;
  reason: string;
  referenceId: string;
}

export interface AdjustFormValue extends StockMoveFormValue {
  direction: 'ADJUSTMENT_IN' | 'ADJUSTMENT_OUT' | '';
}

export interface ReserveFormValue {
  skuId: string;
  warehouseId: string;
  quantity: string;
  referenceId: string;
  reason: string;
}
