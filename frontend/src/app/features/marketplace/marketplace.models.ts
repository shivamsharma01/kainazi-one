export type MarketplaceCapability =
  | 'AUTHENTICATE'
  | 'REFRESH_CREDENTIALS'
  | 'FETCH_ORDERS'
  | 'FETCH_ORDER_DETAIL'
  | 'ACKNOWLEDGE_ORDER'
  | 'FETCH_INVENTORY'
  | 'PUSH_INVENTORY'
  | 'PUSH_FULFILLMENT'
  | 'PUSH_SHIPMENT'
  | 'FETCH_RETURNS'
  | 'WEBHOOK_EVENTS';

export type SyncStatus =
  | 'PENDING'
  | 'PROCESSING'
  | 'SUCCEEDED'
  | 'FAILED'
  | 'FAILED_RETRYABLE'
  | 'RETRY_SCHEDULED'
  | 'CANCELLED';

export type InboundEventStatus =
  | 'RECEIVED'
  | 'PROCESSING'
  | 'SUCCEEDED'
  | 'FAILED'
  | 'DUPLICATE'
  | 'IGNORED';

export interface AdapterInfo {
  marketplaceCode: string;
  integrationVersion: string;
  authenticationType: string;
  capabilities: MarketplaceCapability[];
}

export interface SyncOperation {
  id: string;
  channelConnectionId: string;
  marketplaceCode: string;
  operationType: string;
  direction: 'INBOUND' | 'OUTBOUND';
  status: SyncStatus;
  correlationId: string;
  idempotencyKey: string;
  attemptCount: number;
  startedAt: string | null;
  completedAt: string | null;
  lastErrorCode: string | null;
  lastErrorMessage: string | null;
  resultSummary: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface SyncPage {
  items: SyncOperation[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface InboundEvent {
  id: string;
  channelConnectionId: string;
  marketplaceCode: string;
  eventType: string;
  externalEventId: string | null;
  externalResourceId: string | null;
  receivedAt: string;
  processingStatus: InboundEventStatus;
  processingError: string | null;
  syncOperationId: string | null;
  processedAt: string | null;
  createdAt: string;
  replayEligible?: boolean;
}

export interface InboundEventPage {
  items: InboundEvent[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}
