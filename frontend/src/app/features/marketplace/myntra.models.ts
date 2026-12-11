export type MyntraEnvironment = 'MOCKIFY' | 'PRODUCTION';
export type InventoryAvailableMode = 'ON_HAND_MINUS_RESERVED' | 'ON_HAND';

export interface MyntraMaskedCredentials {
  merchantId: string | null;
  secretKeyConfigured: boolean;
  secretKeyMasked: string | null;
  environment: MyntraEnvironment;
  baseUrl: string | null;
  mockifyBaseUrl: string | null;
  productionBaseUrl: string | null;
  productionBaseUrlConfigured: boolean;
  partnerStore: string | null;
  mockingPartnerName: string | null;
  accessTokenPresent: boolean;
  refreshTokenPresent: boolean;
  tokenExpiresAt: string | null;
  callbackApiKeyConfigured: boolean;
  inventoryAvailableMode: InventoryAvailableMode | null;
  processingSlaDefault: number | null;
}

export interface MyntraCredentialsForm {
  merchantId: string;
  secretKey: string;
  environment: MyntraEnvironment;
  baseUrl: string;
  mockifyBaseUrl: string;
  productionBaseUrl: string;
  productionBaseUrlConfigured: boolean;
  partnerStore: string;
  mockingPartnerName: string;
  callbackApiKey: string;
  inventoryAvailableMode: InventoryAvailableMode;
  processingSlaDefault: number | null;
}

export interface MyntraCallResult {
  syncOperationId: string | null;
  syncStatus: string | null;
  httpStatus: number | null;
  body: unknown;
  rawText: string | null;
  notes: string[] | null;
}

export interface MyntraOrderLink {
  id: string;
  channelConnectionId: string;
  orderId: string;
  sellerOrderId: string;
  createdAt: string;
}

export interface MyntraPacketRef {
  id: string;
  channelConnectionId: string;
  orderId: string | null;
  packetId: string;
  trackingNumber: string | null;
  status: string;
  rawSummary: string | null;
  updatedAt: string;
}

export interface MyntraDocument {
  id: string;
  channelConnectionId: string;
  packetId: string;
  docType: string;
  contentType: string | null;
  byteSize: number;
  checksum: string | null;
  createdAt: string;
}

export interface MyntraDocumentFetch {
  call: MyntraCallResult;
  document: MyntraDocument;
}

export interface MyntraContractEntry {
  number: number;
  name: string;
  method: string;
  path: string;
  classification: string;
  requestShape: string;
  responseShape: string;
  route: string;
  notes: string | null;
}

export interface MyntraEndpoint {
  url: string;
  headers: Record<string, string>;
  method: string;
}

export interface InventoryItemForm {
  sku: string;
  storeCode: string;
  quantity: number | null;
  processingSla: number | null;
}

export interface ReadyToDispatchLineForm {
  sellerOrderId: string;
  orderLineId: string;
  invoiceNumber: string;
  invoiceDate: string;
  unitTotalAmount: number | null;
  taxRate: number | null;
  taxType: string;
  unitTaxAmount: number | null;
  unitTaxableAmount: number | null;
}
