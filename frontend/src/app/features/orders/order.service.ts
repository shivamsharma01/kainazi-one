import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import {
  BulkActionResponse,
  BulkPreviewResponse,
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
      internalOrderId?: string;
      externalOrderId?: string;
      sku?: string;
      warehouseId?: string;
      status?: OrderStatus | '';
      channelConnectionId?: string;
      channelType?: string;
      source?: OrderSource | '';
      fromDate?: string;
      toDate?: string;
      slaBefore?: string;
      slaAfter?: string;
      sort?: string;
    },
    page = 0,
    size = 20,
  ): Promise<OrderPage> {
    let params = new HttpParams().set('page', page).set('size', size);
    const set = (key: string, value?: string) => {
      if (value?.trim()) {
        params = params.set(key, value.trim());
      }
    };
    set('q', filters.q);
    set('internalOrderId', filters.internalOrderId);
    set('externalOrderId', filters.externalOrderId);
    set('sku', filters.sku);
    set('warehouseId', filters.warehouseId);
    set('status', filters.status || undefined);
    set('channelConnectionId', filters.channelConnectionId);
    set('channelType', filters.channelType);
    set('source', filters.source || undefined);
    set('fromDate', filters.fromDate);
    set('toDate', filters.toDate);
    set('slaBefore', filters.slaBefore);
    set('slaAfter', filters.slaAfter);
    set('sort', filters.sort);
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

  previewBulk(
    orderIds: string[],
    action: OrderBulkAction,
    extras?: { warehouseId?: string; batchId?: string },
  ): Promise<BulkPreviewResponse> {
    return firstValueFrom(
      this.http.post<BulkPreviewResponse>('/api/orders/bulk-preview', {
        orderIds,
        action,
        warehouseId: extras?.warehouseId || null,
        batchId: extras?.batchId || null,
      }),
    );
  }

  bulkAction(
    orderIds: string[],
    action: OrderBulkAction,
    reason?: string,
    extras?: { warehouseId?: string; batchId?: string },
  ): Promise<BulkActionResponse> {
    return firstValueFrom(
      this.http.post<BulkActionResponse>('/api/orders/bulk-action', {
        orderIds,
        action,
        reason,
        warehouseId: extras?.warehouseId || null,
        batchId: extras?.batchId || null,
      }),
    );
  }
}
