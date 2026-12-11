import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ChannelConnection, ChannelPage, ChannelStatus, ChannelType } from './channel.models';

@Injectable({ providedIn: 'root' })
export class ChannelService {
  constructor(private readonly http: HttpClient) {}

  list(page = 0, size = 20): Promise<ChannelPage> {
    return firstValueFrom(this.http.get<ChannelPage>('/api/channels', { params: { page, size } }));
  }

  get(id: string): Promise<ChannelConnection> {
    return firstValueFrom(this.http.get<ChannelConnection>(`/api/channels/${id}`));
  }

  create(payload: {
    channelType: ChannelType;
    displayName: string;
    externalAccountId?: string;
  }): Promise<ChannelConnection> {
    return firstValueFrom(this.http.post<ChannelConnection>('/api/channels', payload));
  }

  update(
    id: string,
    payload: { displayName: string; externalAccountId?: string },
  ): Promise<ChannelConnection> {
    return firstValueFrom(this.http.put<ChannelConnection>(`/api/channels/${id}`, payload));
  }

  updateStatus(id: string, status: Extract<ChannelStatus, 'ACTIVE' | 'INACTIVE'>): Promise<ChannelConnection> {
    return firstValueFrom(this.http.patch<ChannelConnection>(`/api/channels/${id}/status`, { status }));
  }
}
