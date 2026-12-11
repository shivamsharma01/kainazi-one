import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import {
  BulkActionResponse,
  OrderBulkAction,
  OrderDetail,
  OrderPage,
  OrderSource,
  OrderStatus,
  StatusHistoryEntry,
} from './order.models';

@Injectable({ providedIn: 'root' })
export class OrderService {
  constructor(private readonly http: HttpClient) {}

  list(
    filters: {
      q?: string;
      status?: OrderStatus | '';
      channelConnectionId?: string;
      source?: OrderSource | '';
      fromDate?: string;
      toDate?: string;
      sort?: string;
    },
    page = 0,
    size = 20,
  ): Promise<OrderPage> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (filters.q?.trim()) {
      params = params.set('q', filters.q.trim());
    }
    if (filters.status) {
      params = params.set('status', filters.status);
    }
    if (filters.channelConnectionId) {
      params = params.set('channelConnectionId', filters.channelConnectionId);
    }
    if (filters.source) {
      params = params.set('source', filters.source);
    }
    if (filters.fromDate) {
      params = params.set('fromDate', filters.fromDate);
    }
    if (filters.toDate) {
      params = params.set('toDate', filters.toDate);
    }
    if (filters.sort) {
      params = params.set('sort', filters.sort);
    }
    return firstValueFrom(this.http.get<OrderPage>('/api/orders', { params }));
  }

  get(id: string): Promise<OrderDetail> {
    return firstValueFrom(this.http.get<OrderDetail>(`/api/orders/${id}`));
  }

  create(payload: Record<string, unknown>): Promise<OrderDetail> {
    return firstValueFrom(this.http.post<OrderDetail>('/api/orders', payload));
  }

  confirm(id: string, reason?: string): Promise<OrderDetail> {
    return firstValueFrom(this.http.post<OrderDetail>(`/api/orders/${id}/confirm`, { reason }));
  }

  hold(id: string, reason?: string): Promise<OrderDetail> {
    return firstValueFrom(this.http.post<OrderDetail>(`/api/orders/${id}/hold`, { reason }));
  }

  reopen(id: string, reason?: string): Promise<OrderDetail> {
    return firstValueFrom(this.http.post<OrderDetail>(`/api/orders/${id}/reopen`, { reason }));
  }

  cancel(id: string, reason: string): Promise<OrderDetail> {
    return firstValueFrom(this.http.post<OrderDetail>(`/api/orders/${id}/cancel`, { reason }));
  }

  history(id: string): Promise<StatusHistoryEntry[]> {
    return firstValueFrom(this.http.get<StatusHistoryEntry[]>(`/api/orders/${id}/history`));
  }

  bulkAction(orderIds: string[], action: OrderBulkAction, reason?: string): Promise<BulkActionResponse> {
    return firstValueFrom(
      this.http.post<BulkActionResponse>('/api/orders/bulk-action', { orderIds, action, reason }),
    );
  }
}
