import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import {
  Warehouse,
  WarehouseMapping,
  WarehouseMappingStatus,
  WarehousePage,
  WarehouseStatus,
} from './warehouse.models';

@Injectable({ providedIn: 'root' })
export class WarehouseService {
  constructor(private readonly http: HttpClient) {}

  list(query: string, status: WarehouseStatus | '', page = 0, size = 20): Promise<WarehousePage> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (query.trim()) {
      params = params.set('q', query.trim());
    }
    if (status) {
      params = params.set('status', status);
    }
    return firstValueFrom(this.http.get<WarehousePage>('/api/warehouses', { params }));
  }

  get(id: string): Promise<Warehouse> {
    return firstValueFrom(this.http.get<Warehouse>(`/api/warehouses/${id}`));
  }

  create(payload: Record<string, string | undefined>): Promise<Warehouse> {
    return firstValueFrom(this.http.post<Warehouse>('/api/warehouses', payload));
  }

  update(id: string, payload: Record<string, string | undefined>): Promise<Warehouse> {
    return firstValueFrom(this.http.put<Warehouse>(`/api/warehouses/${id}`, payload));
  }

  updateStatus(id: string, status: WarehouseStatus): Promise<Warehouse> {
    return firstValueFrom(this.http.patch<Warehouse>(`/api/warehouses/${id}/status`, { status }));
  }

  listMappings(warehouseId: string): Promise<WarehouseMapping[]> {
    return firstValueFrom(this.http.get<WarehouseMapping[]>(`/api/warehouses/${warehouseId}/mappings`));
  }

  createMapping(
    warehouseId: string,
    payload: { channelConnectionId: string; externalWarehouseId: string; externalWarehouseName?: string },
  ): Promise<WarehouseMapping> {
    return firstValueFrom(this.http.post<WarehouseMapping>(`/api/warehouses/${warehouseId}/mappings`, payload));
  }

  updateMapping(
    id: string,
    payload: {
      externalWarehouseId: string;
      externalWarehouseName?: string;
      status?: WarehouseMappingStatus;
    },
  ): Promise<WarehouseMapping> {
    return firstValueFrom(this.http.put<WarehouseMapping>(`/api/warehouse-mappings/${id}`, payload));
  }

  deleteMapping(id: string): Promise<void> {
    return firstValueFrom(this.http.delete<void>(`/api/warehouse-mappings/${id}`));
  }
}
