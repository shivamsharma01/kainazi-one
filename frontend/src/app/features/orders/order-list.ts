import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { parseApiError } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import { Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge } from '../../shared';
import { ChannelConnection } from '../channels/channel.models';
import { ChannelService } from '../channels/channel.service';
import { Warehouse } from '../warehouses/warehouse.models';
import { WarehouseService } from '../warehouses/warehouse.service';
import {
  BulkActionItemResult,
  BulkPreviewItem,
  OrderBulkAction,
  OrderPage,
  OrderSource,
  OrderStatus,
} from './order.models';
import { OrderService } from './order.service';

type FilterSnapshot = {
  q: string;
  internalOrderId: string;
  externalOrderId: string;
  sku: string;
  warehouseId: string;
  statusFilter: OrderStatus | '';
  channelConnectionId: string;
  channelType: string;
  sourceFilter: OrderSource | '';
  fromDate: string;
  toDate: string;
  slaBefore: string;
  sort: string;
};

@Component({
  selector: 'app-order-list',
  imports: [FormsModule, RouterLink, PageHeader, StatusBadge, Alert, EmptyState, LoadingBlock],
  templateUrl: './order-list.html',
  styleUrl: './orders.scss',
})
export class OrderListPage implements OnInit {
  q = '';
  internalOrderId = '';
  externalOrderId = '';
  sku = '';
  warehouseId = '';
  statusFilter: OrderStatus | '' = '';
  channelConnectionId = '';
  channelType = '';
  sourceFilter: OrderSource | '' = '';
  fromDate = '';
  toDate = '';
  slaBefore = '';
  sort = 'orderDate,desc';
  cancelReason = '';
  assignWarehouseId = '';
  addBatchId = '';
  readonly showMoreFilters = signal(false);
  readonly selected = signal<Set<string>>(new Set());
  readonly channels = signal<ChannelConnection[]>([]);
  readonly warehouses = signal<Warehouse[]>([]);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly page = signal<OrderPage | null>(null);
  readonly bulkResults = signal<BulkActionItemResult[] | null>(null);
  readonly preview = signal<BulkPreviewItem[] | null>(null);
  readonly previewSelectionKey = signal<string | null>(null);
  readonly previewError = signal<string | null>(null);
  readonly appliedFilters = signal<FilterSnapshot>(this.snapshotFilters());
  readonly refreshWarning = signal<string | null>(null);

  /** Chips reflect last successfully applied filters, not unsaved drafts. */
  activeFilterChips(): { key: string; label: string }[] {
    const f = this.appliedFilters();
    const chips: { key: string; label: string }[] = [];
    if (f.q.trim()) chips.push({ key: 'q', label: `Search: ${f.q.trim()}` });
    if (f.statusFilter) chips.push({ key: 'status', label: `Status: ${f.statusFilter}` });
    if (f.warehouseId) {
      const name = this.warehouses().find((w) => w.id === f.warehouseId)?.name || f.warehouseId;
      chips.push({ key: 'warehouse', label: `Warehouse: ${name}` });
    }
    if (f.channelConnectionId) {
      const name =
        this.channels().find((c) => c.id === f.channelConnectionId)?.displayName ||
        f.channelConnectionId;
      chips.push({ key: 'channel', label: `Channel: ${name}` });
    }
    if (f.internalOrderId.trim()) {
      chips.push({ key: 'internal', label: `Internal: ${f.internalOrderId.trim()}` });
    }
    if (f.externalOrderId.trim()) {
      chips.push({ key: 'external', label: `Marketplace: ${f.externalOrderId.trim()}` });
    }
    if (f.sku.trim()) chips.push({ key: 'sku', label: `SKU: ${f.sku.trim()}` });
    if (f.channelType) chips.push({ key: 'type', label: `Marketplace: ${f.channelType}` });
    if (f.sourceFilter) chips.push({ key: 'source', label: `Source: ${f.sourceFilter}` });
    if (f.fromDate) chips.push({ key: 'from', label: `From: ${f.fromDate}` });
    if (f.toDate) chips.push({ key: 'to', label: `To: ${f.toDate}` });
    if (f.slaBefore) chips.push({ key: 'sla', label: `SLA before: ${f.slaBefore}` });
    return chips;
  }

  filtersDirty(): boolean {
    return JSON.stringify(this.snapshotFilters()) !== JSON.stringify(this.appliedFilters());
  }

  previewValid(): boolean {
    return this.preview() !== null && this.previewSelectionKey() === this.selectionKey();
  }

  constructor(
    readonly auth: AuthService,
    private readonly orders: OrderService,
    private readonly channelService: ChannelService,
    private readonly warehouseService: WarehouseService,
    private readonly route: ActivatedRoute,
  ) {}

  ngOnInit(): void {
    const status = this.route.snapshot.queryParamMap.get('status');
    if (status) {
      this.statusFilter = status as OrderStatus;
    }
    void this.bootstrap();
  }

  async bootstrap(): Promise<void> {
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      const [channelPage, warehousePage] = await Promise.all([
        this.channelService.list(0, 100),
        this.warehouseService.list('', 'ACTIVE', 0, 100),
      ]);
      this.channels.set(channelPage.items);
      this.warehouses.set(warehousePage.items);
    } catch (error) {
      this.error.set(parseApiError(error, 'Could not load lookup data').message);
    }
    await this.load();
  }

  async load(page = 0): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    this.refreshWarning.set(null);
    try {
      this.page.set(
        await this.orders.list(
          {
            q: this.q,
            internalOrderId: this.internalOrderId,
            externalOrderId: this.externalOrderId,
            sku: this.sku,
            warehouseId: this.warehouseId || undefined,
            status: this.statusFilter,
            channelConnectionId: this.channelConnectionId || undefined,
            channelType: this.channelType || undefined,
            source: this.sourceFilter,
            fromDate: this.fromDate ? new Date(this.fromDate).toISOString() : undefined,
            toDate: this.toDate ? new Date(this.toDate).toISOString() : undefined,
            slaBefore: this.slaBefore ? new Date(this.slaBefore).toISOString() : undefined,
            sort: this.sort,
          },
          page,
          20,
        ),
      );
      this.appliedFilters.set(this.snapshotFilters());
      this.selected.set(new Set());
      this.clearPreview();
    } catch (error) {
      this.error.set(parseApiError(error, 'Could not load orders').message);
      this.page.set(null);
    } finally {
      this.loading.set(false);
    }
  }

  async search(): Promise<void> {
    await this.load(0);
  }

  async resetFilters(): Promise<void> {
    this.q = '';
    this.internalOrderId = '';
    this.externalOrderId = '';
    this.sku = '';
    this.warehouseId = '';
    this.statusFilter = '';
    this.channelConnectionId = '';
    this.channelType = '';
    this.sourceFilter = '';
    this.fromDate = '';
    this.toDate = '';
    this.slaBefore = '';
    this.sort = 'orderDate,desc';
    await this.load(0);
  }

  toggle(id: string, checked: boolean): void {
    const next = new Set(this.selected());
    if (checked) {
      next.add(id);
    } else {
      next.delete(id);
    }
    this.selected.set(next);
    this.clearPreview();
  }

  toggleAll(checked: boolean): void {
    const result = this.page();
    if (!result) {
      return;
    }
    this.selected.set(checked ? new Set(result.items.map((item) => item.id)) : new Set());
    this.clearPreview();
  }

  clearSelection(): void {
    this.selected.set(new Set());
    this.clearPreview();
  }

  async previewAction(action: OrderBulkAction): Promise<boolean> {
    const ids = [...this.selected()];
    if (!ids.length) {
      this.error.set('Select at least one order');
      return false;
    }
    if (this.busy()) {
      return false;
    }
    this.busy.set(true);
    this.error.set(null);
    this.previewError.set(null);
    this.bulkResults.set(null);
    this.clearPreview();
    const key = this.selectionKey();
    try {
      const response = await this.orders.previewBulk(ids, action, {
        warehouseId: this.assignWarehouseId || undefined,
        batchId: this.addBatchId || undefined,
      });
      if (this.selectionKey() !== key) {
        this.previewError.set('Selection changed during preview — preview again');
        return false;
      }
      this.preview.set(response.items);
      this.previewSelectionKey.set(key);
      return true;
    } catch (error) {
      this.clearPreview();
      this.previewError.set(parseApiError(error, 'Could not preview bulk action').message);
      return false;
    } finally {
      this.busy.set(false);
    }
  }

  async bulk(action: OrderBulkAction): Promise<void> {
    const ids = [...this.selected()];
    if (!ids.length) {
      this.error.set('Select at least one order');
      return;
    }
    if (action === 'CANCEL' && !this.cancelReason.trim()) {
      this.error.set('Cancellation reason is required for bulk cancel');
      return;
    }
    if (action === 'ASSIGN_WAREHOUSE' && !this.assignWarehouseId) {
      this.error.set('Select a warehouse for assignment');
      return;
    }
    if (action === 'ADD_TO_BATCH' && !this.addBatchId.trim()) {
      this.error.set('Enter a batch id');
      return;
    }

    const previewOk = await this.previewAction(action);
    if (!previewOk || !this.previewValid()) {
      this.error.set(this.previewError() || 'Preview must succeed before execution');
      return;
    }

    const preview = this.preview();
    const eligible = preview?.filter((item) => item.eligible).length ?? 0;
    const message =
      action === 'CANCEL'
        ? `Cancel ${ids.length} order(s)? Eligible: ${eligible}. This cannot be undone from the list.`
        : `Apply ${action} to ${ids.length} order(s)? Eligible: ${eligible}.`;
    if (!confirm(message)) {
      return;
    }

    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.refreshWarning.set(null);
    this.bulkResults.set(null);
    try {
      const response = await this.orders.bulkAction(
        ids,
        action,
        action === 'CANCEL' ? this.cancelReason.trim() : undefined,
        {
          warehouseId: this.assignWarehouseId || undefined,
          batchId: this.addBatchId.trim() || undefined,
        },
      );
      this.bulkResults.set(response.results);
      this.clearPreview();
      if (response.exportCsv) {
        const blob = new Blob([response.exportCsv], { type: 'text/csv' });
        const url = URL.createObjectURL(blob);
        const anchor = document.createElement('a');
        anchor.href = url;
        anchor.download = 'orders-export.csv';
        anchor.click();
        URL.revokeObjectURL(url);
      }
      try {
        await this.load(this.page()?.page ?? 0);
      } catch {
        this.refreshWarning.set('Bulk action finished, but the list could not refresh. Retry search.');
      }
    } catch (error) {
      this.error.set(parseApiError(error, 'Bulk action failed').message);
    } finally {
      this.busy.set(false);
    }
  }

  private clearPreview(): void {
    this.preview.set(null);
    this.previewSelectionKey.set(null);
  }

  private selectionKey(): string {
    return [...this.selected()].sort().join(',');
  }

  slaLabel(deadline: string | null | undefined, state: string | null | undefined): string {
    if (!deadline) {
      return 'No SLA';
    }
    const due = new Date(deadline);
    if (Number.isNaN(due.getTime())) {
      return deadline;
    }
    const deltaMs = due.getTime() - Date.now();
    const minutes = Math.round(Math.abs(deltaMs) / 60000);
    const hours = Math.floor(minutes / 60);
    const remMin = minutes % 60;
    const span =
      hours > 48
        ? `${Math.floor(hours / 24)}d`
        : hours > 0
          ? `${hours}h ${remMin}m`
          : `${minutes}m`;
    if ((state || '').toUpperCase() === 'OVERDUE' || deltaMs < 0) {
      return `Overdue by ${span}`;
    }
    if ((state || '').toUpperCase() === 'DUE_SOON') {
      return `Due in ${span}`;
    }
    return `Due in ${span}`;
  }

  private snapshotFilters(): FilterSnapshot {
    return {
      q: this.q,
      internalOrderId: this.internalOrderId,
      externalOrderId: this.externalOrderId,
      sku: this.sku,
      warehouseId: this.warehouseId,
      statusFilter: this.statusFilter,
      channelConnectionId: this.channelConnectionId,
      channelType: this.channelType,
      sourceFilter: this.sourceFilter,
      fromDate: this.fromDate,
      toDate: this.toDate,
      slaBefore: this.slaBefore,
      sort: this.sort,
    };
  }
}
