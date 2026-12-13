import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import {
  ActivityEvent,
  BatchDetail,
  BatchPage,
  BatchStatus,
  BatchSummary,
  ExceptionPage,
  ExceptionStatus,
  OpsOrderDetail,
  OrderException,
  Picklist,
  WorkQueuesResponse,
} from './order.models';

@Injectable({ providedIn: 'root' })
export class OrderOpsService {
  constructor(private readonly http: HttpClient) {}

  orderDetail(id: string): Promise<OpsOrderDetail> {
    return firstValueFrom(this.http.get<OpsOrderDetail>(`/api/order-ops/orders/${id}`));
  }

  timeline(id: string): Promise<ActivityEvent[]> {
    return firstValueFrom(this.http.get<ActivityEvent[]>(`/api/order-ops/orders/${id}/timeline`));
  }

  listBatches(status?: BatchStatus | '', page = 0, size = 20): Promise<BatchPage> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (status) {
      params = params.set('status', status);
    }
    return firstValueFrom(this.http.get<BatchPage>('/api/order-ops/batches', { params }));
  }

  createBatch(warehouseId: string): Promise<BatchSummary> {
    return firstValueFrom(
      this.http.post<BatchSummary>('/api/order-ops/batches', { warehouseId }),
    );
  }

  getBatch(id: string): Promise<BatchDetail> {
    return firstValueFrom(this.http.get<BatchDetail>(`/api/order-ops/batches/${id}`));
  }

  addOrders(batchId: string, orderIds: string[]): Promise<BatchDetail> {
    return firstValueFrom(
      this.http.post<BatchDetail>(`/api/order-ops/batches/${batchId}/orders`, { orderIds }),
    );
  }

  removeOrder(batchId: string, orderId: string): Promise<BatchDetail> {
    return firstValueFrom(
      this.http.delete<BatchDetail>(`/api/order-ops/batches/${batchId}/orders/${orderId}`),
    );
  }

  startBatch(id: string): Promise<BatchSummary> {
    return firstValueFrom(this.http.post<BatchSummary>(`/api/order-ops/batches/${id}/start`, {}));
  }

  completeBatch(id: string): Promise<BatchSummary> {
    return firstValueFrom(this.http.post<BatchSummary>(`/api/order-ops/batches/${id}/complete`, {}));
  }

  cancelBatch(id: string): Promise<BatchSummary> {
    return firstValueFrom(this.http.post<BatchSummary>(`/api/order-ops/batches/${id}/cancel`, {}));
  }

  picklist(id: string): Promise<Picklist> {
    return firstValueFrom(this.http.get<Picklist>(`/api/order-ops/batches/${id}/picklist`));
  }

  /** Authenticated printable HTML (Bearer via HttpClient interceptor). */
  picklistHtml(id: string): Promise<string> {
    return firstValueFrom(
      this.http.get(`/api/order-ops/batches/${id}/picklist.html`, { responseType: 'text' }),
    );
  }

  workQueues(): Promise<WorkQueuesResponse> {
    return firstValueFrom(this.http.get<WorkQueuesResponse>('/api/order-ops/work-queues'));
  }

  listExceptions(
    filters: { status?: ExceptionStatus | ''; orderId?: string; type?: string },
    page = 0,
    size = 20,
  ): Promise<ExceptionPage> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (filters.status) {
      params = params.set('status', filters.status);
    }
    if (filters.orderId) {
      params = params.set('orderId', filters.orderId);
    }
    if (filters.type) {
      params = params.set('type', filters.type);
    }
    return firstValueFrom(this.http.get<ExceptionPage>('/api/order-ops/exceptions', { params }));
  }

  getException(id: string): Promise<{ exception: OrderException; history: unknown[] }> {
    return firstValueFrom(this.http.get<{ exception: OrderException; history: unknown[] }>(`/api/order-ops/exceptions/${id}`));
  }

  resolveException(id: string, note?: string): Promise<OrderException> {
    return firstValueFrom(
      this.http.post<OrderException>(`/api/order-ops/exceptions/${id}/resolve`, { note }),
    );
  }
}
