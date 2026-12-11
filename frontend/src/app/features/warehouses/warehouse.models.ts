export type WarehouseStatus = 'ACTIVE' | 'INACTIVE';
export type WarehouseMappingStatus = 'ACTIVE' | 'INACTIVE';

export interface Warehouse {
  id: string;
  tenantId: string;
  name: string;
  code: string;
  description: string | null;
  addressLine1: string;
  addressLine2: string | null;
  city: string;
  state: string;
  postalCode: string;
  country: string;
  contactPerson: string | null;
  contactPhone: string | null;
  status: WarehouseStatus;
  mappingCount: number;
  createdAt: string;
  updatedAt: string;
}

export interface WarehousePage {
  items: Warehouse[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface WarehouseMapping {
  id: string;
  tenantId: string;
  warehouseId: string;
  channelConnectionId: string;
  externalWarehouseId: string;
  externalWarehouseName: string | null;
  status: WarehouseMappingStatus;
  createdAt: string;
  updatedAt: string;
}

export interface WarehouseFormValue {
  name: string;
  code: string;
  description: string;
  addressLine1: string;
  addressLine2: string;
  city: string;
  state: string;
  postalCode: string;
  country: string;
  contactPerson: string;
  contactPhone: string;
}

export interface WarehouseMappingFormValue {
  channelConnectionId: string;
  externalWarehouseId: string;
  externalWarehouseName: string;
}
