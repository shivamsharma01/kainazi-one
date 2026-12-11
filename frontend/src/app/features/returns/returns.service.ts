import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import {
  CreateCustomerReturnPayload,
  CreateRtoPayload,
  Eligibility,
  InspectPayload,
  ReceivePayload,
  ReturnDetail,
  ReturnListFilters,
  ReturnPage,
  ReturnStatusHistoryEntry,
} from './returns.models';

@Injectable({ providedIn: 'root' })
export class ReturnsService {
  constructor(private readonly http: HttpClient) {}

  list(filters: ReturnListFilters, page = 0, size = 20): Promise<ReturnPage> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (filters.q?.trim()) {
      params = params.set('q', filters.q.trim());
    }
    if (filters.returnType) {
      params = params.set('returnType', filters.returnType);
    }
    if (filters.status) {
      params = params.set('status', filters.status);
    }
    if (filters.warehouseId?.trim()) {
      params = params.set('warehouseId', filters.warehouseId.trim());
    }
    if (filters.fromDate) {
      params = params.set('fromDate', `${filters.fromDate}T00:00:00Z`);
    }
    if (filters.toDate) {
      params = params.set('toDate', `${filters.toDate}T23:59:59Z`);
    }
    return firstValueFrom(this.http.get<ReturnPage>('/api/returns', { params }));
  }

  get(id: string): Promise<ReturnDetail> {
    return firstValueFrom(this.http.get<ReturnDetail>(`/api/returns/${id}`));
  }

  history(id: string): Promise<ReturnStatusHistoryEntry[]> {
    return firstValueFrom(this.http.get<ReturnStatusHistoryEntry[]>(`/api/returns/${id}/history`));
  }

  eligibility(orderId: string): Promise<Eligibility> {
    return firstValueFrom(this.http.get<Eligibility>(`/api/orders/${orderId}/return-eligibility`));
  }

  createCustomerReturn(orderId: string, payload: CreateCustomerReturnPayload): Promise<ReturnDetail> {
    return firstValueFrom(this.http.post<ReturnDetail>(`/api/orders/${orderId}/returns`, payload));
  }

  createRto(shipmentId: string, payload: CreateRtoPayload): Promise<ReturnDetail> {
    return firstValueFrom(this.http.post<ReturnDetail>(`/api/shipments/${shipmentId}/rto`, payload));
  }

  approve(id: string, reason?: string): Promise<ReturnDetail> {
    return firstValueFrom(this.http.post<ReturnDetail>(`/api/returns/${id}/approve`, { reason }));
  }

  markInTransit(id: string, reason?: string): Promise<ReturnDetail> {
    return firstValueFrom(this.http.post<ReturnDetail>(`/api/returns/${id}/mark-in-transit`, { reason }));
  }

  reject(id: string, reason: string): Promise<ReturnDetail> {
    return firstValueFrom(this.http.post<ReturnDetail>(`/api/returns/${id}/reject`, { reason }));
  }

  cancel(id: string, reason: string): Promise<ReturnDetail> {
    return firstValueFrom(this.http.post<ReturnDetail>(`/api/returns/${id}/cancel`, { reason }));
  }

  receive(id: string, payload: ReceivePayload): Promise<ReturnDetail> {
    return firstValueFrom(this.http.post<ReturnDetail>(`/api/returns/${id}/receive`, payload));
  }

  inspect(id: string, payload: InspectPayload): Promise<ReturnDetail> {
    return firstValueFrom(this.http.post<ReturnDetail>(`/api/returns/${id}/inspect`, payload));
  }

  complete(id: string, reason?: string): Promise<ReturnDetail> {
    return firstValueFrom(this.http.post<ReturnDetail>(`/api/returns/${id}/complete`, { reason }));
  }
}
