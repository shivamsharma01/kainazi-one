import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import {
  FulfillmentDetail,
  FulfillmentPackage,
  FulfillmentPage,
  FulfillmentStatus,
  PickTask,
  Shipment,
  StatusHistoryEntry,
} from './fulfillment.models';

@Injectable({ providedIn: 'root' })
export class FulfillmentService {
  constructor(private readonly http: HttpClient) {}

  list(
    filters: { q?: string; status?: FulfillmentStatus | ''; orderId?: string; warehouseId?: string },
    page = 0,
    size = 20,
  ): Promise<FulfillmentPage> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (filters.q?.trim()) {
      params = params.set('q', filters.q.trim());
    }
    if (filters.status) {
      params = params.set('status', filters.status);
    }
    if (filters.orderId) {
      params = params.set('orderId', filters.orderId);
    }
    if (filters.warehouseId) {
      params = params.set('warehouseId', filters.warehouseId);
    }
    return firstValueFrom(this.http.get<FulfillmentPage>('/api/fulfillments', { params }));
  }

  get(id: string): Promise<FulfillmentDetail> {
    return firstValueFrom(this.http.get<FulfillmentDetail>(`/api/fulfillments/${id}`));
  }

  create(orderId: string, items?: { orderItemId: string; quantity: number }[]): Promise<FulfillmentDetail> {
    return firstValueFrom(
      this.http.post<FulfillmentDetail>(`/api/orders/${orderId}/fulfillments`, { items: items ?? [] }),
    );
  }

  history(id: string): Promise<StatusHistoryEntry[]> {
    return firstValueFrom(this.http.get<StatusHistoryEntry[]>(`/api/fulfillments/${id}/history`));
  }

  pickTasks(id: string, warehouseId?: string): Promise<PickTask[]> {
    let params = new HttpParams();
    if (warehouseId) {
      params = params.set('warehouseId', warehouseId);
    }
    return firstValueFrom(this.http.get<PickTask[]>(`/api/fulfillments/${id}/pick-tasks`, { params }));
  }

  pick(taskId: string, quantity: number): Promise<PickTask> {
    return firstValueFrom(this.http.post<PickTask>(`/api/pick-tasks/${taskId}/pick`, { quantity }));
  }

  completePick(taskId: string): Promise<PickTask> {
    return firstValueFrom(this.http.post<PickTask>(`/api/pick-tasks/${taskId}/complete`, {}));
  }

  createPackage(
    fulfillmentId: string,
    payload: {
      packageReference?: string;
      weightKg?: number;
      lengthCm?: number;
      widthCm?: number;
      heightCm?: number;
    },
  ): Promise<FulfillmentPackage> {
    return firstValueFrom(this.http.post<FulfillmentPackage>(`/api/fulfillments/${fulfillmentId}/packages`, payload));
  }

  addPackageItem(packageId: string, fulfillmentItemId: string, quantity: number): Promise<FulfillmentPackage> {
    return firstValueFrom(
      this.http.post<FulfillmentPackage>(`/api/packages/${packageId}/items`, { fulfillmentItemId, quantity }),
    );
  }

  pack(packageId: string): Promise<FulfillmentPackage> {
    return firstValueFrom(this.http.post<FulfillmentPackage>(`/api/packages/${packageId}/pack`, {}));
  }

  dispatch(packageId: string, carrierName?: string, trackingNumber?: string): Promise<Shipment> {
    return firstValueFrom(
      this.http.post<Shipment>(`/api/packages/${packageId}/dispatch`, { carrierName, trackingNumber }),
    );
  }
}
