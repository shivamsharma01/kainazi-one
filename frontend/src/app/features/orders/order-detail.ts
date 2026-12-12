import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ActivityEvent, OrderDetail, OrderException, StatusHistoryEntry } from './order.models';
import { OrderOpsService } from './order-ops.service';
import { OrderService } from './order.service';

@Component({
  selector: 'app-order-detail',
  imports: [FormsModule, RouterLink],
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

  constructor(
    readonly auth: AuthService,
    private readonly orders: OrderService,
    private readonly orderOps: OrderOpsService,
    private readonly route: ActivatedRoute,
    private readonly router: Router,
  ) {}

  async ngOnInit(): Promise<void> {
    if (!this.auth.user()) {
      await this.auth.loadMe();
    }
    await this.reload();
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
    } catch {
      this.error.set('Could not load that order');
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

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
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
    try {
      this.order.set(await work());
      this.history.set(await this.orders.history(this.order()!.id));
      this.message.set(`Order ${action}ed`);
      this.reason = '';
    } catch (error) {
      const apiError = error as HttpErrorResponse;
      this.error.set(apiError.error?.error || `Could not ${action} the order`);
    } finally {
      this.busy.set(false);
    }
  }
}
