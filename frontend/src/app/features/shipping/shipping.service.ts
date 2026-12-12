import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import {
  CourierConfig,
  CourierConfigStatus,
  CourierEnvironment,
  CourierProviderCode,
  LabelMeta,
  ShipmentPage,
  ShipmentShipping,
  TrackingEvent,
  TrackingStatus,
} from './shipping.models';

@Injectable({ providedIn: 'root' })
export class ShippingService {
  constructor(private readonly http: HttpClient) {}

  listShipments(
    page = 0,
    size = 20,
    filters?: { q?: string; bookingStatus?: string },
  ): Promise<ShipmentPage> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (filters?.q?.trim()) {
      params = params.set('q', filters.q.trim());
    }
    if (filters?.bookingStatus) {
      params = params.set('bookingStatus', filters.bookingStatus);
    }
    return firstValueFrom(this.http.get<ShipmentPage>('/api/shipments', { params }));
  }

  getShipping(shipmentId: string): Promise<ShipmentShipping> {
    return firstValueFrom(this.http.get<ShipmentShipping>(`/api/shipments/${shipmentId}/shipping`));
  }

  book(shipmentId: string, courierConfigId: string, idempotencyKey?: string): Promise<ShipmentShipping> {
    return firstValueFrom(
      this.http.post<ShipmentShipping>(`/api/shipments/${shipmentId}/book`, {
        courierConfigId,
        idempotencyKey,
      }),
    );
  }

  bookManual(
    shipmentId: string,
    trackingNumber: string,
    carrierName?: string,
    idempotencyKey?: string,
  ): Promise<ShipmentShipping> {
    return firstValueFrom(
      this.http.post<ShipmentShipping>(`/api/shipments/${shipmentId}/book-manual`, {
        trackingNumber,
        carrierName,
        idempotencyKey,
      }),
    );
  }

  cancelBooking(shipmentId: string): Promise<ShipmentShipping> {
    return firstValueFrom(this.http.post<ShipmentShipping>(`/api/shipments/${shipmentId}/cancel-booking`, {}));
  }

  generateLabel(shipmentId: string): Promise<LabelMeta> {
    return firstValueFrom(this.http.post<LabelMeta>(`/api/shipments/${shipmentId}/labels`, {}));
  }

  listLabels(shipmentId: string): Promise<LabelMeta[]> {
    return firstValueFrom(this.http.get<LabelMeta[]>(`/api/shipments/${shipmentId}/labels`));
  }

  downloadLabel(labelId: string): Promise<Blob> {
    return firstValueFrom(
      this.http.get(`/api/shipping-labels/${labelId}/download`, { responseType: 'blob' }),
    );
  }

  listTracking(shipmentId: string): Promise<TrackingEvent[]> {
    return firstValueFrom(this.http.get<TrackingEvent[]>(`/api/shipments/${shipmentId}/tracking`));
  }

  addManualTracking(
    shipmentId: string,
    payload: { status: TrackingStatus; description?: string; location?: string },
  ): Promise<TrackingEvent> {
    return firstValueFrom(this.http.post<TrackingEvent>(`/api/shipments/${shipmentId}/tracking`, payload));
  }

  syncTracking(shipmentId: string): Promise<TrackingEvent[]> {
    return firstValueFrom(this.http.post<TrackingEvent[]>(`/api/shipments/${shipmentId}/tracking/sync`, {}));
  }

  listCourierConfigs(): Promise<CourierConfig[]> {
    return firstValueFrom(this.http.get<CourierConfig[]>('/api/courier-configurations'));
  }

  getCourierConfig(id: string): Promise<CourierConfig> {
    return firstValueFrom(this.http.get<CourierConfig>(`/api/courier-configurations/${id}`));
  }

  createCourierConfig(payload: {
    providerCode: CourierProviderCode;
    displayName: string;
    environment: CourierEnvironment;
    credentialsJson?: string;
  }): Promise<CourierConfig> {
    return firstValueFrom(this.http.post<CourierConfig>('/api/courier-configurations', payload));
  }

  updateCourierConfig(
    id: string,
    payload: {
      displayName: string;
      status: CourierConfigStatus;
      environment: CourierEnvironment;
      credentialsJson?: string;
    },
  ): Promise<CourierConfig> {
    return firstValueFrom(this.http.put<CourierConfig>(`/api/courier-configurations/${id}`, payload));
  }

  deactivateCourierConfig(id: string): Promise<CourierConfig> {
    return firstValueFrom(this.http.patch<CourierConfig>(`/api/courier-configurations/${id}/deactivate`, {}));
  }
}
