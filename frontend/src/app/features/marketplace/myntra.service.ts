import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ChannelConnection } from '../channels/channel.models';
import {
  InventoryItemForm,
  MyntraCallResult,
  MyntraContractEntry,
  MyntraCredentialsForm,
  MyntraDocument,
  MyntraDocumentFetch,
  MyntraEndpoint,
  MyntraMaskedCredentials,
  MyntraOrderLink,
  MyntraPacketRef,
  ReadyToDispatchLineForm,
} from './myntra.models';

@Injectable({ providedIn: 'root' })
export class MyntraService {
  constructor(private readonly http: HttpClient) {}

  private base(connectionId: string): string {
    return `/api/marketplace/myntra/connections/${connectionId}`;
  }

  contract(): Promise<MyntraContractEntry[]> {
    return firstValueFrom(this.http.get<MyntraContractEntry[]>('/api/marketplace/myntra/contract'));
  }

  getCredentials(connectionId: string): Promise<MyntraMaskedCredentials> {
    return firstValueFrom(this.http.get<MyntraMaskedCredentials>(`${this.base(connectionId)}/credentials`));
  }

  integrationStatus(
    connectionId: string,
  ): Promise<{ credentialsConfigured: boolean; environment: 'MOCKIFY' | 'PRODUCTION' | null; production: boolean }> {
    return firstValueFrom(
      this.http.get<{
        credentialsConfigured: boolean;
        environment: 'MOCKIFY' | 'PRODUCTION' | null;
        production: boolean;
      }>(`${this.base(connectionId)}/integration-status`),
    );
  }

  upsertCredentials(connectionId: string, form: MyntraCredentialsForm): Promise<ChannelConnection> {
    const payload: Record<string, unknown> = {
      merchantId: form.merchantId.trim(),
      environment: form.environment,
      productionBaseUrlConfigured: form.productionBaseUrlConfigured,
      inventoryAvailableMode: form.inventoryAvailableMode,
    };
    if (form.secretKey.trim()) {
      payload['secretKey'] = form.secretKey.trim();
    }
    if (form.baseUrl.trim()) {
      payload['baseUrl'] = form.baseUrl.trim();
    }
    if (form.mockifyBaseUrl.trim()) {
      payload['mockifyBaseUrl'] = form.mockifyBaseUrl.trim();
    }
    if (form.productionBaseUrl.trim()) {
      payload['productionBaseUrl'] = form.productionBaseUrl.trim();
    }
    if (form.partnerStore.trim()) {
      payload['partnerStore'] = form.partnerStore.trim();
    }
    if (form.mockingPartnerName.trim()) {
      payload['mockingPartnerName'] = form.mockingPartnerName.trim();
    }
    if (form.callbackApiKey.trim()) {
      payload['callbackApiKey'] = form.callbackApiKey.trim();
    }
    if (form.processingSlaDefault != null) {
      payload['processingSlaDefault'] = form.processingSlaDefault;
    }
    return firstValueFrom(
      this.http.put<ChannelConnection>(`${this.base(connectionId)}/credentials`, payload),
    );
  }

  generateToken(connectionId: string): Promise<ChannelConnection> {
    return firstValueFrom(this.http.post<ChannelConnection>(`${this.base(connectionId)}/token/generate`, {}));
  }

  refreshToken(connectionId: string): Promise<MyntraCallResult> {
    return firstValueFrom(this.http.post<MyntraCallResult>(`${this.base(connectionId)}/token/refresh`, {}));
  }

  updateInventory(
    connectionId: string,
    items: InventoryItemForm[],
    async = false,
  ): Promise<MyntraCallResult> {
    return firstValueFrom(
      this.http.post<MyntraCallResult>(`${this.base(connectionId)}/inventory/update`, {
        items: items.map((item) => ({
          sku: item.sku.trim(),
          storeCode: item.storeCode.trim(),
          quantity: item.quantity,
          processingSla: item.processingSla,
        })),
        async,
      }),
    );
  }

  searchInventory(connectionId: string, skus: string[]): Promise<MyntraCallResult> {
    return firstValueFrom(
      this.http.post<MyntraCallResult>(`${this.base(connectionId)}/inventory/search`, { skus }),
    );
  }

  upsertSkus(connectionId: string, items: { sku: string; price: number }[]): Promise<MyntraCallResult> {
    return firstValueFrom(
      this.http.put<MyntraCallResult>(`${this.base(connectionId)}/catalog/skus`, { items }),
    );
  }

  upsertWarehouses(
    connectionId: string,
    items: { warehouseName: string; skus: string[] }[],
  ): Promise<MyntraCallResult> {
    return firstValueFrom(
      this.http.put<MyntraCallResult>(`${this.base(connectionId)}/catalog/warehouses`, { items }),
    );
  }

  getOrder(connectionId: string, sellerOrderId: string): Promise<MyntraCallResult> {
    return firstValueFrom(
      this.http.get<MyntraCallResult>(`${this.base(connectionId)}/orders/${encodeURIComponent(sellerOrderId)}`),
    );
  }

  readyToDispatch(
    connectionId: string,
    warehouse: string,
    lines: ReadyToDispatchLineForm[],
    sellerInvoice: boolean,
  ): Promise<MyntraCallResult> {
    const orderLines = lines.map((line) => {
      const base = {
        sellerOrderId: line.sellerOrderId.trim(),
        orderLineId: line.orderLineId.trim(),
      };
      if (!sellerInvoice) {
        return base;
      }
      return {
        ...base,
        invoiceNumber: line.invoiceNumber.trim(),
        invoiceDate: line.invoiceDate.trim(),
        unitTotalAmount: line.unitTotalAmount,
        taxEntries: [
          {
            taxRate: line.taxRate,
            taxType: line.taxType.trim() || 'GST',
            unitTaxAmount: line.unitTaxAmount,
            unitTaxableAmount: line.unitTaxableAmount,
          },
        ],
      };
    });
    return firstValueFrom(
      this.http.put<MyntraCallResult>(`${this.base(connectionId)}/orders/ready-to-dispatch`, {
        warehouse: warehouse.trim(),
        orderLines,
      }),
    );
  }

  readyToShip(connectionId: string, trackingNumber: string): Promise<MyntraCallResult> {
    return firstValueFrom(
      this.http.put<MyntraCallResult>(
        `${this.base(connectionId)}/tracking-numbers/${encodeURIComponent(trackingNumber)}/ready-to-ship`,
        {},
      ),
    );
  }

  cancelItems(
    connectionId: string,
    sellerOrderId: string,
    items: { orderLineId: string; comment: string }[],
  ): Promise<MyntraCallResult> {
    return firstValueFrom(
      this.http.put<MyntraCallResult>(
        `${this.base(connectionId)}/orders/${encodeURIComponent(sellerOrderId)}/cancel-items`,
        { items },
      ),
    );
  }

  linkOrder(connectionId: string, sellerOrderId: string, orderId: string): Promise<MyntraOrderLink> {
    return firstValueFrom(
      this.http.post<MyntraOrderLink>(
        `${this.base(connectionId)}/orders/${encodeURIComponent(sellerOrderId)}/link`,
        { orderId },
      ),
    );
  }

  listLinks(connectionId: string): Promise<MyntraOrderLink[]> {
    return firstValueFrom(this.http.get<MyntraOrderLink[]>(`${this.base(connectionId)}/links`));
  }

  registerPacket(
    connectionId: string,
    payload: { packetId: string; trackingNumber?: string; orderId?: string },
  ): Promise<MyntraPacketRef> {
    return firstValueFrom(this.http.post<MyntraPacketRef>(`${this.base(connectionId)}/packets`, payload));
  }

  listPackets(connectionId: string): Promise<MyntraPacketRef[]> {
    return firstValueFrom(this.http.get<MyntraPacketRef[]>(`${this.base(connectionId)}/packets`));
  }

  getPacket(connectionId: string, packetId: string): Promise<MyntraCallResult> {
    return firstValueFrom(
      this.http.get<MyntraCallResult>(`${this.base(connectionId)}/packets/${encodeURIComponent(packetId)}`),
    );
  }

  fetchInvoice(connectionId: string, packetId: string): Promise<MyntraDocumentFetch> {
    return firstValueFrom(
      this.http.post<MyntraDocumentFetch>(
        `${this.base(connectionId)}/packets/${encodeURIComponent(packetId)}/documents/invoice`,
        {},
      ),
    );
  }

  fetchShippingLabel(connectionId: string, packetId: string): Promise<MyntraDocumentFetch> {
    return firstValueFrom(
      this.http.post<MyntraDocumentFetch>(
        `${this.base(connectionId)}/packets/${encodeURIComponent(packetId)}/documents/shipping-label`,
        {},
      ),
    );
  }

  listDocuments(connectionId: string, packetId: string): Promise<MyntraDocument[]> {
    return firstValueFrom(
      this.http.get<MyntraDocument[]>(
        `${this.base(connectionId)}/packets/${encodeURIComponent(packetId)}/documents`,
      ),
    );
  }

  documentContentUrl(documentId: string): string {
    return `/api/marketplace/myntra/documents/${documentId}/content`;
  }

  downloadDocumentContent(documentId: string): Promise<Blob> {
    return firstValueFrom(
      this.http.get(`/api/marketplace/myntra/documents/${documentId}/content`, { responseType: 'blob' }),
    );
  }

  mockOrder(
    connectionId: string,
    payload: {
      endpoint: MyntraEndpoint;
      processingTime: number | null;
      skus: string[];
      warehouse: string;
      internalOrderId?: string;
    },
  ): Promise<MyntraCallResult> {
    return firstValueFrom(
      this.http.post<MyntraCallResult>(`${this.base(connectionId)}/simulator/orders`, payload),
    );
  }

  simulatePacket(
    connectionId: string,
    packetId: string,
    event: 'shipped' | 'delivered' | 'lost',
    endpoint: MyntraEndpoint,
  ): Promise<MyntraCallResult> {
    return firstValueFrom(
      this.http.put<MyntraCallResult>(
        `${this.base(connectionId)}/simulator/packets/${encodeURIComponent(packetId)}/${event}`,
        { endpoint },
      ),
    );
  }

  simulateOrderLines(
    connectionId: string,
    sellerOrderId: string,
    action: 'item-cancellation' | 'onhold',
    endpoint: MyntraEndpoint,
    orderLineIds: string[],
  ): Promise<MyntraCallResult> {
    return firstValueFrom(
      this.http.put<MyntraCallResult>(
        `${this.base(connectionId)}/simulator/orders/${encodeURIComponent(sellerOrderId)}/${action}`,
        { endpoint, orderLineIds },
      ),
    );
  }

  simulateUnhold(connectionId: string, sellerOrderId: string, endpoint: MyntraEndpoint): Promise<MyntraCallResult> {
    return firstValueFrom(
      this.http.put<MyntraCallResult>(
        `${this.base(connectionId)}/simulator/orders/${encodeURIComponent(sellerOrderId)}/unhold`,
        { url: endpoint.url, headers: endpoint.headers, method: endpoint.method },
      ),
    );
  }

  simulateRto(connectionId: string, packetId: string, endpoint: MyntraEndpoint): Promise<MyntraCallResult> {
    return firstValueFrom(
      this.http.post<MyntraCallResult>(
        `${this.base(connectionId)}/simulator/returns/rto/${encodeURIComponent(packetId)}`,
        { url: endpoint.url, headers: endpoint.headers, method: endpoint.method },
      ),
    );
  }

  simulateRtoUpdate(connectionId: string, packetId: string, endpoint: MyntraEndpoint): Promise<MyntraCallResult> {
    return firstValueFrom(
      this.http.put<MyntraCallResult>(
        `${this.base(connectionId)}/simulator/returns/rto/${encodeURIComponent(packetId)}/update`,
        { url: endpoint.url, headers: endpoint.headers, method: endpoint.method },
      ),
    );
  }

  simulateRtv(
    connectionId: string,
    endpoint: MyntraEndpoint,
    sellerOrderId: string,
    orderLineId: string,
  ): Promise<MyntraCallResult> {
    return firstValueFrom(
      this.http.post<MyntraCallResult>(`${this.base(connectionId)}/simulator/returns/rtv`, {
        endpoint,
        sellerOrderId,
        orderLineId,
      }),
    );
  }

  simulateRtvUpdate(connectionId: string, returnId: string, endpoint: MyntraEndpoint): Promise<MyntraCallResult> {
    return firstValueFrom(
      this.http.put<MyntraCallResult>(
        `${this.base(connectionId)}/simulator/returns/rtv/${encodeURIComponent(returnId)}/update`,
        { url: endpoint.url, headers: endpoint.headers, method: endpoint.method },
      ),
    );
  }
}
