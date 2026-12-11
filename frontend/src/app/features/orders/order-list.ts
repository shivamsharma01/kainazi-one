import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ChannelConnection } from '../channels/channel.models';
import { ChannelService } from '../channels/channel.service';
import {
  BulkActionItemResult,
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
  statusFilter: OrderStatus | '' = '';
  channelConnectionId = '';
  sourceFilter: OrderSource | '' = '';
  fromDate = '';
  toDate = '';
  sort = 'orderDate,desc';
  cancelReason = '';
  readonly selected = signal<Set<string>>(new Set());
  readonly channels = signal<ChannelConnection[]>([]);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly page = signal<OrderPage | null>(null);
  readonly bulkResults = signal<BulkActionItemResult[] | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly orders: OrderService,
    private readonly channelService: ChannelService,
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
      const channelPage = await this.channelService.list(0, 100);
      this.channels.set(channelPage.items);
    } catch {
      this.error.set('Could not load channels');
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
            status: this.statusFilter,
            channelConnectionId: this.channelConnectionId || undefined,
            source: this.sourceFilter,
            fromDate: this.fromDate ? new Date(this.fromDate).toISOString() : undefined,
            toDate: this.toDate ? new Date(this.toDate).toISOString() : undefined,
            sort: this.sort,
          },
          page,
          20,
        ),
      );
      this.selected.set(new Set());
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
    if (!confirm(`Apply ${action} to ${ids.length} order(s)?`)) {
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
      );
      this.bulkResults.set(response.results);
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
