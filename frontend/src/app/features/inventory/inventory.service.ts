import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import {
  InventoryBalance,
  InventoryBalancePage,
  InventoryMovementPage,
  InventoryMovementType,
  InventoryReservation,
} from './inventory.models';

@Injectable({ providedIn: 'root' })
export class InventoryService {
  constructor(private readonly http: HttpClient) {}

  listBalances(filters: { skuId?: string; warehouseId?: string }, page = 0, size = 20): Promise<InventoryBalancePage> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (filters.skuId) {
      params = params.set('skuId', filters.skuId);
    }
    if (filters.warehouseId) {
      params = params.set('warehouseId', filters.warehouseId);
    }
    return firstValueFrom(this.http.get<InventoryBalancePage>('/api/inventory/balances', { params }));
  }

  getBalance(id: string): Promise<InventoryBalance> {
    return firstValueFrom(this.http.get<InventoryBalance>(`/api/inventory/balances/${id}`));
  }

  receive(payload: {
    skuId: string;
    warehouseId: string;
    quantity: number;
    reason?: string;
    referenceId?: string;
  }): Promise<InventoryBalance> {
    return firstValueFrom(this.http.post<InventoryBalance>('/api/inventory/receive', payload));
  }

  issue(payload: {
    skuId: string;
    warehouseId: string;
    quantity: number;
    reason?: string;
    referenceId?: string;
  }): Promise<InventoryBalance> {
    return firstValueFrom(this.http.post<InventoryBalance>('/api/inventory/issue', payload));
  }

  adjust(payload: {
    skuId: string;
    warehouseId: string;
    quantity: number;
    direction: 'ADJUSTMENT_IN' | 'ADJUSTMENT_OUT';
    reason: string;
    referenceId?: string;
  }): Promise<InventoryBalance> {
    return firstValueFrom(this.http.post<InventoryBalance>('/api/inventory/adjust', payload));
  }

  reserve(payload: {
    skuId: string;
    warehouseId: string;
    quantity: number;
    referenceId: string;
    reason?: string;
  }): Promise<InventoryReservation> {
    return firstValueFrom(this.http.post<InventoryReservation>('/api/inventory/reservations', payload));
  }

  release(payload: {
    skuId: string;
    warehouseId: string;
    referenceId: string;
    reason?: string;
  }): Promise<InventoryReservation> {
    return firstValueFrom(this.http.post<InventoryReservation>('/api/inventory/reservations/release', payload));
  }

  listMovements(
    filters: {
      skuId?: string;
      warehouseId?: string;
      movementType?: InventoryMovementType | '';
      referenceId?: string;
    },
    page = 0,
    size = 20,
  ): Promise<InventoryMovementPage> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (filters.skuId) {
      params = params.set('skuId', filters.skuId);
    }
    if (filters.warehouseId) {
      params = params.set('warehouseId', filters.warehouseId);
    }
    if (filters.movementType) {
      params = params.set('movementType', filters.movementType);
    }
    if (filters.referenceId?.trim()) {
      params = params.set('referenceId', filters.referenceId.trim());
    }
    return firstValueFrom(this.http.get<InventoryMovementPage>('/api/inventory/movements', { params }));
  }
}
