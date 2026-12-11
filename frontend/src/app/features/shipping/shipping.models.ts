export type CourierProviderCode = 'MANUAL' | 'MOCK';
export type CourierConfigStatus = 'ACTIVE' | 'INACTIVE';
export type CourierEnvironment = 'TEST' | 'PRODUCTION';
export type CourierCapability =
  | 'SERVICEABILITY'
  | 'BOOK'
  | 'CANCEL'
  | 'LABEL'
  | 'TRACK'
  | 'WEBHOOK';

export type TrackingStatus =
  | 'LABEL_CREATED'
  | 'BOOKED'
  | 'PICKED_UP'
  | 'IN_TRANSIT'
  | 'OUT_FOR_DELIVERY'
  | 'DELIVERED'
  | 'DELIVERY_FAILED'
  | 'RETURN_TO_ORIGIN'
  | 'CANCELLED'
  | 'UNKNOWN';

export type TrackingEventSource = 'MANUAL' | 'API' | 'WEBHOOK';

export const TRACKING_STATUSES: TrackingStatus[] = [
  'LABEL_CREATED',
  'BOOKED',
  'PICKED_UP',
  'IN_TRANSIT',
  'OUT_FOR_DELIVERY',
  'DELIVERED',
  'DELIVERY_FAILED',
  'RETURN_TO_ORIGIN',
  'CANCELLED',
  'UNKNOWN',
];

export interface CourierConfig {
  id: string;
  providerCode: CourierProviderCode;
  displayName: string;
  status: CourierConfigStatus;
  environment: CourierEnvironment;
  capabilities: CourierCapability[];
  credentialsConfigured: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface LabelMeta {
  id: string;
  shipmentId: string;
  contentType: string;
  fileName: string;
  byteSize: number;
  providerCode: string | null;
  createdAt: string;
}

export interface TrackingEvent {
  id: string;
  shipmentId: string;
  providerEventId: string | null;
  providerStatus: string | null;
  status: TrackingStatus;
  description: string | null;
  location: string | null;
  eventAt: string;
  receivedAt: string;
  source: TrackingEventSource;
}

export interface ShipmentShipping {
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
  labels: LabelMeta[];
  trackingEvents: TrackingEvent[];
}

export interface ShipmentSummary {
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

export interface ShipmentPage {
  items: ShipmentSummary[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}
