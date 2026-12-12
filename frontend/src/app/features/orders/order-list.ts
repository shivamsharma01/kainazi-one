import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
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

  activeFilterChips(): { key: string; label: string }[] {
    const chips: { key: string; label: string }[] = [];
    if (this.q.trim()) chips.push({ key: 'q', label: `Search: ${this.q.trim()}` });
    if (this.statusFilter) chips.push({ key: 'status', label: `Status: ${this.statusFilter}` });
    if (this.warehouseId) {
      const name = this.warehouses().find((w) => w.id === this.warehouseId)?.name || this.warehouseId;
      chips.push({ key: 'warehouse', label: `Warehouse: ${name}` });
    }
    if (this.channelConnectionId) {
      const name =
        this.channels().find((c) => c.id === this.channelConnectionId)?.displayName ||
        this.channelConnectionId;
      chips.push({ key: 'channel', label: `Channel: ${name}` });
    }
    if (this.internalOrderId.trim()) {
      chips.push({ key: 'internal', label: `Internal: ${this.internalOrderId.trim()}` });
    }
    if (this.externalOrderId.trim()) {
      chips.push({ key: 'external', label: `Marketplace: ${this.externalOrderId.trim()}` });
    }
    if (this.sku.trim()) chips.push({ key: 'sku', label: `SKU: ${this.sku.trim()}` });
    if (this.channelType) chips.push({ key: 'type', label: `Marketplace: ${this.channelType}` });
    if (this.sourceFilter) chips.push({ key: 'source', label: `Source: ${this.sourceFilter}` });
    if (this.fromDate) chips.push({ key: 'from', label: `From: ${this.fromDate}` });
    if (this.toDate) chips.push({ key: 'to', label: `To: ${this.toDate}` });
    if (this.slaBefore) chips.push({ key: 'sla', label: `SLA before: ${this.slaBefore}` });
    return chips;
  }

  constructor(
    readonly auth: AuthService,
    private readonly orders: OrderService,
    private readonly channelService: ChannelService,
    private readonly warehouseService: WarehouseService,
  ) {}

  ngOnInit(): void {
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
    } catch {
      this.error.set('Could not load lookup data');
    }
    await this.load();
  }

  async load(page = 0): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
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
      this.selected.set(new Set());
      this.preview.set(null);
    } catch {
      this.error.set('Could not load orders');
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
  }

  toggleAll(checked: boolean): void {
    const result = this.page();
    if (!result) {
      return;
    }
    this.selected.set(checked ? new Set(result.items.map((item) => item.id)) : new Set());
  }

  clearSelection(): void {
    this.selected.set(new Set());
    this.preview.set(null);
  }

  async previewAction(action: OrderBulkAction): Promise<void> {
    const ids = [...this.selected()];
    if (!ids.length) {
      this.error.set('Select at least one order');
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      const response = await this.orders.previewBulk(ids, action, {
        warehouseId: this.assignWarehouseId || undefined,
        batchId: this.addBatchId || undefined,
      });
      this.preview.set(response.items);
    } catch {
      this.error.set('Could not preview bulk action');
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
    await this.previewAction(action);
    const preview = this.preview();
    const eligible = preview?.filter((item) => item.eligible).length ?? 0;
    const message =
      action === 'CANCEL'
        ? `Cancel ${ids.length} order(s)? Eligible: ${eligible}. This cannot be undone from the list.`
        : `Apply ${action} to ${ids.length} order(s)? Eligible: ${eligible}.`;
    if (!confirm(message)) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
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
      if (response.exportCsv) {
        const blob = new Blob([response.exportCsv], { type: 'text/csv' });
        const url = URL.createObjectURL(blob);
        const anchor = document.createElement('a');
        anchor.href = url;
        anchor.download = 'orders-export.csv';
        anchor.click();
        URL.revokeObjectURL(url);
      }
      await this.load(this.page()?.page ?? 0);
    } catch {
      this.error.set('Bulk action failed');
    } finally {
      this.busy.set(false);
    }
  }
}
