import { Component, OnInit, computed, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { parseApiError } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import { ChannelConnection } from '../channels/channel.models';
import { ChannelService } from '../channels/channel.service';
import { InboundEventPage, SyncPage } from './marketplace.models';
import { MarketplaceService } from './marketplace.service';
import {
  InventoryItemForm,
  MyntraCallResult,
  MyntraCredentialsForm,
  MyntraEndpoint,
  MyntraMaskedCredentials,
  MyntraOrderLink,
  MyntraPacketRef,
  ReadyToDispatchLineForm,
} from './myntra.models';
import { MyntraService } from './myntra.service';
import { Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge } from '../../shared';

type DetailTab = 'config' | 'dashboard' | 'inventory' | 'orders' | 'simulator';

@Component({
  selector: 'app-myntra-detail',
  imports: [FormsModule, RouterLink, Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge],
  templateUrl: './myntra-detail.html',
  styleUrl: './marketplace.scss',
})
export class MyntraDetailPage implements OnInit {
  connectionId = '';
  readonly tab = signal<DetailTab>('dashboard');
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);
  readonly lastResult = signal<MyntraCallResult | null>(null);

  readonly connection = signal<ChannelConnection | null>(null);
  readonly credentials = signal<MyntraMaskedCredentials | null>(null);
  readonly syncPage = signal<SyncPage | null>(null);
  readonly eventPage = signal<InboundEventPage | null>(null);
  readonly links = signal<MyntraOrderLink[]>([]);
  readonly packets = signal<MyntraPacketRef[]>([]);

  form: MyntraCredentialsForm = this.emptyForm();

  inventoryItems: InventoryItemForm[] = [{ sku: '', storeCode: '', quantity: null, processingSla: null }];
  inventoryAsync = false;
  searchSkus = '';
  skuSetup = '';
  skuPrice = 0;
  warehouseName = '';
  warehouseSkus = '';

  sellerOrderId = '';
  linkOrderId = '';
  rtdWarehouse = '';
  sellerInvoice = false;
  rtdLines: ReadyToDispatchLineForm[] = [this.emptyRtdLine()];
  cancelLineId = '';
  cancelComment = '';
  trackingNumber = '';
  packetId = '';
  registerTracking = '';
  registerOrderId = '';

  callbackUrl = '';
  callbackApiKeyHeader = '';
  mockSkus = '';
  mockWarehouse = '';
  mockProcessingTime: number | null = 30;
  simSellerOrderId = '';
  simPacketId = '';
  simOrderLineIds = '';
  simReturnId = '';
  simRtvOrderLineId = '';

  readonly isOwner = computed(() => this.auth.user()?.role === 'OWNER');
  /** Known only when credentials are configured; never inferred as MOCKIFY from missing data. */
  readonly integrationEnvironment = signal<'MOCKIFY' | 'PRODUCTION' | null>(null);
  readonly credentialsConfigured = signal(false);
  readonly environmentLabel = computed(() => {
    if (!this.credentialsConfigured()) {
      return 'UNVERIFIED';
    }
    return this.integrationEnvironment() ?? 'UNKNOWN';
  });
  readonly isMockify = computed(
    () => this.credentialsConfigured() && this.integrationEnvironment() === 'MOCKIFY',
  );
  readonly productionBlocked = computed(
    () =>
      this.integrationEnvironment() === 'PRODUCTION' &&
      !(this.credentials()?.productionBaseUrlConfigured ?? false),
  );

  constructor(
    readonly auth: AuthService,
    private readonly route: ActivatedRoute,
    private readonly channels: ChannelService,
    private readonly marketplace: MarketplaceService,
    private readonly myntra: MyntraService,
  ) {}

  ngOnInit(): void {
    this.connectionId = this.route.snapshot.paramMap.get('connectionId') ?? '';
    this.callbackUrl = `${window.location.origin}/api/marketplace/myntra/callbacks/${this.connectionId}`;
    void this.load();
  }

  setTab(tab: DetailTab): void {
    this.tab.set(tab);
  }

  async load(): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      const connection = await this.channels.get(this.connectionId);
      if (connection.channelType !== 'MYNTRA') {
        this.error.set('This connection is not a Myntra channel');
        this.connection.set(connection);
        return;
      }
      this.connection.set(connection);
      await this.refreshPanelData();
      try {
        const status = await this.myntra.integrationStatus(this.connectionId);
        this.credentialsConfigured.set(status.credentialsConfigured);
        this.integrationEnvironment.set(status.environment);
      } catch {
        this.credentialsConfigured.set(false);
        this.integrationEnvironment.set(null);
      }
      if (this.isOwner()) {
        try {
          const masked = await this.myntra.getCredentials(this.connectionId);
          this.credentials.set(masked);
          this.applyMasked(masked);
          this.credentialsConfigured.set(true);
          this.integrationEnvironment.set(masked.environment);
        } catch {
          this.credentials.set(null);
        }
      }
    } catch {
      this.error.set('Could not load Myntra connection');
    } finally {
      this.loading.set(false);
    }
  }

  async refreshPanelData(): Promise<void> {
    const [syncPage, eventPage, links, packets] = await Promise.all([
      this.marketplace.listSync(this.connectionId, 0, 20),
      this.marketplace.listEvents(this.connectionId, 0, 20),
      this.myntra.listLinks(this.connectionId),
      this.myntra.listPackets(this.connectionId),
    ]);
    this.syncPage.set(syncPage);
    this.eventPage.set(eventPage);
    this.links.set(links);
    this.packets.set(packets);
  }

  async saveCredentials(): Promise<void> {
    if (!this.isOwner()) {
      this.error.set('Only OWNER can update Myntra credentials');
      return;
    }
    await this.run(async () => {
      const updated = await this.myntra.upsertCredentials(this.connectionId, this.form);
      this.connection.set(updated);
      const masked = await this.myntra.getCredentials(this.connectionId);
      this.credentials.set(masked);
      this.applyMasked(masked);
      this.form.secretKey = '';
      this.form.callbackApiKey = '';
      this.message.set('Credentials saved (encrypted)');
    }, 'Could not save credentials');
  }

  async generateToken(): Promise<void> {
    await this.run(async () => {
      const updated = await this.myntra.generateToken(this.connectionId);
      this.connection.set(updated);
      const masked = await this.myntra.getCredentials(this.connectionId);
      this.credentials.set(masked);
      this.message.set('Token generated');
    }, 'Token generation failed');
  }

  async refreshToken(): Promise<void> {
    await this.run(async () => {
      const result = await this.myntra.refreshToken(this.connectionId);
      this.lastResult.set(result);
      const masked = await this.myntra.getCredentials(this.connectionId);
      this.credentials.set(masked);
      this.message.set('Token refresh completed');
    }, 'Token refresh failed');
  }

  async submitInventory(): Promise<void> {
    const eligible = this.selectCompleteInventoryRows();
    if (eligible === null) {
      return;
    }
    await this.run(async () => {
      const result = await this.myntra.updateInventory(
        this.connectionId,
        eligible,
        this.inventoryAsync,
      );
      this.lastResult.set(result);
      await this.refreshPanelData();
      this.message.set(`Inventory update submitted (${eligible.length} row(s))`);
    }, 'Inventory update failed');
  }

  async searchInventory(): Promise<void> {
    const skus = this.searchSkus
      .split(/[,\s]+/)
      .map((s) => s.trim())
      .filter(Boolean);
    await this.run(async () => {
      this.lastResult.set(await this.myntra.searchInventory(this.connectionId, skus));
      this.message.set('Inventory search completed');
    }, 'Inventory search failed');
  }

  async submitSkuSetup(): Promise<void> {
    await this.run(async () => {
      this.lastResult.set(
        await this.myntra.upsertSkus(this.connectionId, [
          { sku: this.skuSetup.trim(), price: this.skuPrice },
        ]),
      );
      this.message.set('SKU setup submitted');
    }, 'SKU setup failed');
  }

  async submitWarehouseSetup(): Promise<void> {
    const skus = this.warehouseSkus
      .split(/[,\s]+/)
      .map((s) => s.trim())
      .filter(Boolean);
    await this.run(async () => {
      this.lastResult.set(
        await this.myntra.upsertWarehouses(this.connectionId, [
          { warehouseName: this.warehouseName.trim(), skus },
        ]),
      );
      this.message.set('Warehouse setup submitted');
    }, 'Warehouse setup failed');
  }

  async retrieveOrder(): Promise<void> {
    await this.run(async () => {
      this.lastResult.set(await this.myntra.getOrder(this.connectionId, this.sellerOrderId.trim()));
      this.message.set('Order retrieved (raw response — mapping blocked until callback schema is verified)');
    }, 'Order retrieval failed');
  }

  async linkOrder(): Promise<void> {
    await this.run(async () => {
      await this.myntra.linkOrder(this.connectionId, this.sellerOrderId.trim(), this.linkOrderId.trim());
      await this.refreshPanelData();
      this.message.set('Seller order linked to internal order');
    }, 'Could not link order');
  }

  async submitRtd(): Promise<void> {
    const eligible = this.selectCompleteRtdLines();
    if (eligible === null) {
      return;
    }
    await this.run(async () => {
      this.lastResult.set(
        await this.myntra.readyToDispatch(
          this.connectionId,
          this.rtdWarehouse,
          eligible,
          this.sellerInvoice,
        ),
      );
      await this.refreshPanelData();
      this.message.set(`Ready-to-dispatch submitted (${eligible.length} line(s))`);
    }, 'Ready-to-dispatch failed');
  }

  async submitReadyToShip(): Promise<void> {
    await this.run(async () => {
      this.lastResult.set(await this.myntra.readyToShip(this.connectionId, this.trackingNumber.trim()));
      await this.refreshPanelData();
      this.message.set('Ready-to-ship submitted');
    }, 'Ready-to-ship failed');
  }

  async cancelItems(): Promise<void> {
    await this.run(async () => {
      this.lastResult.set(
        await this.myntra.cancelItems(this.connectionId, this.sellerOrderId.trim(), [
          { orderLineId: this.cancelLineId.trim(), comment: this.cancelComment.trim() },
        ]),
      );
      this.message.set('Seller cancellation submitted');
    }, 'Seller cancellation failed');
  }

  async registerPacket(): Promise<void> {
    await this.run(async () => {
      await this.myntra.registerPacket(this.connectionId, {
        packetId: this.packetId.trim(),
        trackingNumber: this.registerTracking.trim() || undefined,
        orderId: this.registerOrderId.trim() || undefined,
      });
      await this.refreshPanelData();
      this.message.set('Packet reference registered');
    }, 'Could not register packet');
  }

  async fetchPacket(): Promise<void> {
    await this.run(async () => {
      this.lastResult.set(await this.myntra.getPacket(this.connectionId, this.packetId.trim()));
      this.message.set('Packet retrieved');
    }, 'Packet retrieval failed');
  }

  async fetchInvoice(): Promise<void> {
    await this.run(async () => {
      const result = await this.myntra.fetchInvoice(this.connectionId, this.packetId.trim());
      this.lastResult.set(result.call);
      await this.downloadStoredDocument(result.document.id, `myntra-invoice-${this.packetId.trim()}.pdf`);
      this.message.set(
        `Myntra invoice document fetched and downloaded (${result.document.byteSize} bytes). This is the stored partner document, not a Kainazi-generated invoice.`,
      );
    }, 'Invoice download failed');
  }

  async fetchLabel(): Promise<void> {
    await this.run(async () => {
      const result = await this.myntra.fetchShippingLabel(this.connectionId, this.packetId.trim());
      this.lastResult.set(result.call);
      await this.downloadStoredDocument(
        result.document.id,
        `myntra-shipping-label-${this.packetId.trim()}.pdf`,
      );
      this.message.set(
        `Myntra shipping label fetched and downloaded (${result.document.byteSize} bytes). This is the stored partner label.`,
      );
    }, 'Shipping label download failed');
  }

  private async downloadStoredDocument(documentId: string, fileName: string): Promise<void> {
    const blob = await this.myntra.downloadDocumentContent(documentId);
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.download = fileName;
    anchor.click();
    URL.revokeObjectURL(url);
  }

  async createMockOrder(): Promise<void> {
    if (!this.guardSimulator()) {
      return;
    }
    const skus = this.mockSkus
      .split(/[,\s]+/)
      .map((s) => s.trim())
      .filter(Boolean);
    await this.run(async () => {
      this.lastResult.set(
        await this.myntra.mockOrder(this.connectionId, {
          endpoint: this.endpoint(),
          processingTime: this.mockProcessingTime,
          skus,
          warehouse: this.mockWarehouse.trim(),
          internalOrderId: this.linkOrderId.trim() || undefined,
        }),
      );
      await this.refreshPanelData();
      this.message.set('Mock order requested (use returned sellerOrderId for further tests)');
    }, 'Mock order failed');
  }

  async simPacket(event: 'shipped' | 'delivered' | 'lost'): Promise<void> {
    if (!this.guardSimulator()) {
      return;
    }
    await this.run(async () => {
      this.lastResult.set(
        await this.myntra.simulatePacket(this.connectionId, this.simPacketId.trim(), event, this.endpoint()),
      );
      await this.refreshPanelData();
      this.message.set(`Simulator ${event} requested`);
    }, `Simulator ${event} failed`);
  }

  async simItemCancel(): Promise<void> {
    if (!this.guardSimulator()) {
      return;
    }
    const lines = this.simOrderLineIds
      .split(/[,\s]+/)
      .map((s) => s.trim())
      .filter(Boolean);
    await this.run(async () => {
      this.lastResult.set(
        await this.myntra.simulateOrderLines(
          this.connectionId,
          this.simSellerOrderId.trim(),
          'item-cancellation',
          this.endpoint(),
          lines,
        ),
      );
      await this.refreshPanelData();
      this.message.set('Customer item cancellation simulated');
    }, 'Item cancellation simulation failed');
  }

  async simOnHold(): Promise<void> {
    if (!this.guardSimulator()) {
      return;
    }
    const lines = this.simOrderLineIds
      .split(/[,\s]+/)
      .map((s) => s.trim())
      .filter(Boolean);
    await this.run(async () => {
      this.lastResult.set(
        await this.myntra.simulateOrderLines(
          this.connectionId,
          this.simSellerOrderId.trim(),
          'onhold',
          this.endpoint(),
          lines,
        ),
      );
      this.message.set('On-hold simulated');
    }, 'On-hold simulation failed');
  }

  async simUnhold(): Promise<void> {
    if (!this.guardSimulator()) {
      return;
    }
    await this.run(async () => {
      this.lastResult.set(
        await this.myntra.simulateUnhold(this.connectionId, this.simSellerOrderId.trim(), this.endpoint()),
      );
      this.message.set('Unhold simulated');
    }, 'Unhold simulation failed');
  }

  async simRto(): Promise<void> {
    if (!this.guardSimulator()) {
      return;
    }
    await this.run(async () => {
      this.lastResult.set(await this.myntra.simulateRto(this.connectionId, this.simPacketId.trim(), this.endpoint()));
      await this.refreshPanelData();
      this.message.set('RTO create simulated');
    }, 'RTO simulation failed');
  }

  async simRtoUpdate(): Promise<void> {
    if (!this.guardSimulator()) {
      return;
    }
    await this.run(async () => {
      this.lastResult.set(
        await this.myntra.simulateRtoUpdate(this.connectionId, this.simPacketId.trim(), this.endpoint()),
      );
      this.message.set('RTO update simulated');
    }, 'RTO update failed');
  }

  async simRtv(): Promise<void> {
    if (!this.guardSimulator()) {
      return;
    }
    await this.run(async () => {
      this.lastResult.set(
        await this.myntra.simulateRtv(
          this.connectionId,
          this.endpoint(),
          this.simSellerOrderId.trim(),
          this.simRtvOrderLineId.trim(),
        ),
      );
      await this.refreshPanelData();
      this.message.set('RTV create simulated');
    }, 'RTV simulation failed');
  }

  async simRtvUpdate(): Promise<void> {
    if (!this.guardSimulator()) {
      return;
    }
    await this.run(async () => {
      this.lastResult.set(
        await this.myntra.simulateRtvUpdate(this.connectionId, this.simReturnId.trim(), this.endpoint()),
      );
      this.message.set('RTV update simulated');
    }, 'RTV update failed');
  }

  addInventoryRow(): void {
    this.inventoryItems = [...this.inventoryItems, { sku: '', storeCode: '', quantity: null, processingSla: null }];
  }

  addRtdLine(): void {
    this.rtdLines = [...this.rtdLines, this.emptyRtdLine()];
  }

  failedOps(): number {
    return this.syncPage()?.items.filter((op) => op.status === 'FAILED' || op.status === 'FAILED_RETRYABLE' || op.status === 'RETRY_SCHEDULED').length ?? 0;
  }

  lastInventorySync(): string {
    const op = this.syncPage()?.items.find(
      (item) => item.operationType.includes('INVENTORY') && item.status === 'SUCCEEDED',
    );
    return op?.completedAt || op?.createdAt || '—';
  }

  resultPreview(): string {
    const result = this.lastResult();
    if (!result) {
      return '';
    }
    if (result.rawText) {
      return result.rawText.slice(0, 2000);
    }
    try {
      return JSON.stringify(result.body, null, 2).slice(0, 2000);
    } catch {
      return String(result.body);
    }
  }

  private guardSimulator(): boolean {
    if (!this.credentialsConfigured() || this.integrationEnvironment() == null) {
      this.error.set('Simulator controls require a verified MOCKIFY environment');
      return false;
    }
    if (!this.isMockify()) {
      this.error.set('Simulator controls are unavailable for PRODUCTION connections');
      return false;
    }
    return true;
  }

  private endpoint(): MyntraEndpoint {
    const headers: Record<string, string> = { 'Content-Type': 'application/json' };
    if (this.callbackApiKeyHeader.trim()) {
      headers['x-api-key'] = this.callbackApiKeyHeader.trim();
    }
    return {
      url: this.callbackUrl.trim(),
      headers,
      method: 'POST',
    };
  }

  private applyMasked(masked: MyntraMaskedCredentials): void {
    this.form = {
      merchantId: masked.merchantId ?? '',
      secretKey: '',
      environment: masked.environment ?? 'MOCKIFY',
      baseUrl: masked.baseUrl ?? '',
      mockifyBaseUrl: masked.mockifyBaseUrl ?? '',
      productionBaseUrl: masked.productionBaseUrl ?? '',
      productionBaseUrlConfigured: masked.productionBaseUrlConfigured,
      partnerStore: masked.partnerStore ?? 'Myntra',
      mockingPartnerName: masked.mockingPartnerName ?? '',
      callbackApiKey: '',
      inventoryAvailableMode: masked.inventoryAvailableMode ?? 'ON_HAND_MINUS_RESERVED',
      processingSlaDefault: masked.processingSlaDefault,
    };
  }

  private emptyForm(): MyntraCredentialsForm {
    return {
      merchantId: '',
      secretKey: '',
      environment: 'MOCKIFY',
      baseUrl: 'http://pretrtest-neo.myntapi.com',
      mockifyBaseUrl: '',
      productionBaseUrl: '',
      productionBaseUrlConfigured: false,
      partnerStore: 'Myntra',
      mockingPartnerName: '',
      callbackApiKey: '',
      inventoryAvailableMode: 'ON_HAND_MINUS_RESERVED',
      processingSlaDefault: null,
    };
  }

  /** Used by tests and the Add line control. */
  emptyRtdLine(): ReadyToDispatchLineForm {
    return {
      sellerOrderId: '',
      orderLineId: '',
      invoiceNumber: '',
      invoiceDate: '',
      unitTotalAmount: null,
      taxRate: null,
      taxType: 'GST',
      unitTaxAmount: null,
      unitTaxableAmount: null,
    };
  }

  /**
   * Completely blank rows are ignored. Partially filled rows block submit so no eligible
   * line is silently dropped while another incomplete row disappears.
   */
  selectCompleteRtdLines(): ReadyToDispatchLineForm[] | null {
    const complete: ReadyToDispatchLineForm[] = [];
    const partialIndexes: number[] = [];
    this.rtdLines.forEach((line, index) => {
      const hasIds = Boolean(line.sellerOrderId.trim() && line.orderLineId.trim());
      const touched =
        Boolean(line.sellerOrderId.trim()) ||
        Boolean(line.orderLineId.trim()) ||
        Boolean(line.invoiceNumber.trim()) ||
        Boolean(line.invoiceDate.trim()) ||
        line.unitTotalAmount != null ||
        line.taxRate != null ||
        Boolean(line.taxType.trim() && line.taxType.trim() !== 'GST') ||
        line.unitTaxAmount != null ||
        line.unitTaxableAmount != null;
      if (hasIds) {
        if (this.sellerInvoice) {
          const invoiceReady =
            Boolean(line.invoiceNumber.trim()) &&
            Boolean(line.invoiceDate.trim()) &&
            line.unitTotalAmount != null &&
            line.taxRate != null &&
            line.unitTaxAmount != null &&
            line.unitTaxableAmount != null;
          if (!invoiceReady) {
            partialIndexes.push(index + 1);
            return;
          }
        }
        complete.push(line);
      } else if (touched) {
        partialIndexes.push(index + 1);
      }
    });
    if (partialIndexes.length) {
      this.error.set(
        `RTD line(s) ${partialIndexes.join(', ')} are incomplete. Finish or clear them before submit — partial lines are not dropped silently.`,
      );
      return null;
    }
    if (!complete.length) {
      this.error.set('Add at least one complete RTD line (seller order ID and order line ID)');
      return null;
    }
    return complete;
  }

  selectCompleteInventoryRows(): InventoryItemForm[] | null {
    const complete: InventoryItemForm[] = [];
    const partialIndexes: number[] = [];
    this.inventoryItems.forEach((item, index) => {
      const hasKeys = Boolean(item.sku.trim() && item.storeCode.trim());
      const touched =
        Boolean(item.sku.trim()) ||
        Boolean(item.storeCode.trim()) ||
        item.quantity != null ||
        item.processingSla != null;
      if (hasKeys) {
        complete.push(item);
      } else if (touched) {
        partialIndexes.push(index + 1);
      }
    });
    if (partialIndexes.length) {
      this.error.set(
        `Inventory row(s) ${partialIndexes.join(', ')} are incomplete. Finish or clear them before submit.`,
      );
      return null;
    }
    if (!complete.length) {
      this.error.set('Add at least one complete inventory row (SKU and store code)');
      return null;
    }
    return complete;
  }

  private async run(action: () => Promise<void>, failMessage: string): Promise<void> {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.message.set(null);
    try {
      await action();
    } catch (error) {
      this.error.set(parseApiError(error, failMessage).message);
    } finally {
      this.busy.set(false);
    }
  }
}
