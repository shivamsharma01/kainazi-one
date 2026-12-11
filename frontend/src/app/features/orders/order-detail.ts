import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { OrderDetail, StatusHistoryEntry } from './order.models';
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
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly orders: OrderService,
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
      this.order.set(await this.orders.get(id));
      this.history.set(await this.orders.history(id));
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
