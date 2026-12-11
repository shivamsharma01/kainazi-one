import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ChannelConnection } from '../channels/channel.models';
import { AdapterInfo, InboundEvent, InboundEventPage, SyncOperation, SyncPage } from './marketplace.models';

@Injectable({ providedIn: 'root' })
export class MarketplaceService {
  constructor(private readonly http: HttpClient) {}

  listAdapters(): Promise<AdapterInfo[]> {
    return firstValueFrom(this.http.get<AdapterInfo[]>('/api/marketplace/adapters'));
  }

  upsertCredentials(
    connectionId: string,
    payload: { authType: string; credentialsJson: string; integrationVersion?: string },
  ): Promise<ChannelConnection> {
    return firstValueFrom(
      this.http.put<ChannelConnection>(`/api/marketplace/connections/${connectionId}/credentials`, payload),
    );
  }

  authenticate(connectionId: string): Promise<ChannelConnection> {
    return firstValueFrom(
      this.http.post<ChannelConnection>(`/api/marketplace/connections/${connectionId}/authenticate`, {}),
    );
  }

  listSync(channelConnectionId?: string, page = 0, size = 20): Promise<SyncPage> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (channelConnectionId) {
      params = params.set('channelConnectionId', channelConnectionId);
    }
    return firstValueFrom(this.http.get<SyncPage>('/api/marketplace/sync-operations', { params }));
  }

  getSync(id: string): Promise<SyncOperation> {
    return firstValueFrom(this.http.get<SyncOperation>(`/api/marketplace/sync-operations/${id}`));
  }

  listEvents(channelConnectionId?: string, page = 0, size = 20): Promise<InboundEventPage> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (channelConnectionId) {
      params = params.set('channelConnectionId', channelConnectionId);
    }
    return firstValueFrom(this.http.get<InboundEventPage>('/api/marketplace/inbound-events', { params }));
  }

  replayEvent(id: string): Promise<InboundEvent> {
    return firstValueFrom(this.http.post<InboundEvent>(`/api/marketplace/inbound-events/${id}/replay`, {}));
  }

  importOrder(connectionId: string, externalOrderId: string): Promise<{ sync: SyncOperation; order: { id: string } }> {
    return firstValueFrom(
      this.http.post<{ sync: SyncOperation; order: { id: string } }>(
        `/api/marketplace/connections/${connectionId}/orders/import`,
        { externalOrderId },
      ),
    );
  }
}
