import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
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
  imports: [FormsModule, RouterLink],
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
  readonly selected = signal<Set<string>>(new Set());
  readonly channels = signal<ChannelConnection[]>([]);
  readonly warehouses = signal<Warehouse[]>([]);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly page = signal<OrderPage | null>(null);
  readonly bulkResults = signal<BulkActionItemResult[] | null>(null);
  readonly preview = signal<BulkPreviewItem[] | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly orders: OrderService,
    private readonly channelService: ChannelService,
    private readonly warehouseService: WarehouseService,
    private readonly router: Router,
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
    if (!confirm(`Apply ${action} to ${ids.length} order(s)? Eligible: ${eligible}.`)) {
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

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }
}
