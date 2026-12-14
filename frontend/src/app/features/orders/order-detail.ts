import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { parseApiError } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import { Alert, LoadingBlock, PageHeader, StatusBadge } from '../../shared';
import { ActivityEvent, OrderDetail, OrderException, StatusHistoryEntry } from './order.models';
import { OrderOpsService } from './order-ops.service';
import { OrderService } from './order.service';

@Component({
  selector: 'app-order-detail',
  imports: [FormsModule, RouterLink, PageHeader, StatusBadge, Alert, LoadingBlock],
  templateUrl: './order-detail.html',
  styleUrl: './orders.scss',
})
export class OrderDetailPage implements OnInit {
  reason = '';
  readonly order = signal<OrderDetail | null>(null);
  readonly history = signal<StatusHistoryEntry[]>([]);
  readonly timeline = signal<ActivityEvent[]>([]);
  readonly openExceptions = signal<OrderException[]>([]);
  readonly batchId = signal<string | null>(null);
  readonly batchNumber = signal<string | null>(null);
  readonly fulfillmentStatus = signal<string | null>(null);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);
  readonly refreshWarning = signal<string | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly orders: OrderService,
    private readonly orderOps: OrderOpsService,
    private readonly route: ActivatedRoute,
  ) {}

  async ngOnInit(): Promise<void> {
    if (!this.auth.user()) {
      await this.auth.loadMe();
    }
    await this.reload();
  }

  canFulfill(order: OrderDetail): boolean {
    return (
      order.status === 'CONFIRMED' ||
      order.status === 'PROCESSING' ||
      order.status === 'PARTIALLY_FULFILLED'
    );
  }

  async reload(): Promise<void> {
    const id = this.route.snapshot.paramMap.get('id');
    if (!id) {
      this.error.set('Order not found');
      this.loading.set(false);
      return;
    }
    this.loading.set(true);
    this.error.set(null);
    try {
      const [order, history, ops] = await Promise.all([
        this.orders.get(id),
        this.orders.history(id),
        this.orderOps.orderDetail(id),
      ]);
      this.order.set(order);
      this.history.set(history);
      this.timeline.set(ops.timeline);
      this.openExceptions.set(ops.openExceptions);
      this.batchId.set(ops.batchId);
      this.batchNumber.set(ops.batchNumber);
      this.fulfillmentStatus.set(ops.fulfillmentStatus);
    } catch (error) {
      this.error.set(parseApiError(error, 'Could not load that order').message);
      this.order.set(null);
    } finally {
      this.loading.set(false);
    }
  }

  async confirm(): Promise<void> {
    await this.run('confirm', () => this.orders.confirm(this.order()!.id, this.reason.trim() || undefined));
  }

  async hold(): Promise<void> {
    await this.run('hold', () => this.orders.hold(this.order()!.id, this.reason.trim() || undefined));
  }

  async reopen(): Promise<void> {
    await this.run('reopen', () => this.orders.reopen(this.order()!.id, this.reason.trim() || undefined));
  }

  async cancel(): Promise<void> {
    if (!this.reason.trim()) {
      this.error.set('Cancellation reason is required');
      return;
    }
    await this.run('cancel', () => this.orders.cancel(this.order()!.id, this.reason.trim()));
  }

  private async run(action: string, work: () => Promise<OrderDetail>): Promise<void> {
    if (!this.order()) {
      return;
    }
    if (!confirm(`${action[0].toUpperCase()}${action.slice(1)} this order?`)) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.message.set(null);
    this.refreshWarning.set(null);
    try {
      this.order.set(await work());
      this.message.set(`Order ${action}ed`);
      this.reason = '';
      try {
        const id = this.order()!.id;
        const [history, ops] = await Promise.all([this.orders.history(id), this.orderOps.orderDetail(id)]);
        this.history.set(history);
        this.timeline.set(ops.timeline);
        this.openExceptions.set(ops.openExceptions);
        this.batchId.set(ops.batchId);
        this.batchNumber.set(ops.batchNumber);
        this.fulfillmentStatus.set(ops.fulfillmentStatus);
      } catch {
        this.refreshWarning.set(
          'Action saved, but related history could not refresh. Use Reload to update the timeline.',
        );
      }
    } catch (error) {
      this.error.set(parseApiError(error, `Could not ${action} the order`).message);
    } finally {
      this.busy.set(false);
    }
  }
}
