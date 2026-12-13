import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { parseApiError } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import { Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge } from '../../shared';
import { OrderService } from './order.service';
import { BatchDetail, Picklist } from './order.models';
import { OrderOpsService } from './order-ops.service';

@Component({
  selector: 'app-batch-detail',
  imports: [FormsModule, RouterLink, PageHeader, StatusBadge, Alert, EmptyState, LoadingBlock],
  templateUrl: './batch-detail.html',
  styleUrl: './orders.scss',
})
export class BatchDetailPage implements OnInit {
  orderIdsText = '';
  readonly detail = signal<BatchDetail | null>(null);
  readonly picklist = signal<Picklist | null>(null);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly orderOps: OrderOpsService,
    private readonly orders: OrderService,
    private readonly route: ActivatedRoute,
  ) {}

  ngOnInit(): void {
    void this.reload();
  }

  async reload(): Promise<void> {
    const id = this.route.snapshot.paramMap.get('id');
    if (!id) {
      this.error.set('Batch not found');
      this.loading.set(false);
      return;
    }
    this.loading.set(true);
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      this.detail.set(await this.orderOps.getBatch(id));
      this.picklist.set(null);
    } catch {
      this.error.set('Could not load batch');
    } finally {
      this.loading.set(false);
    }
  }

  async addOrders(): Promise<void> {
    const id = this.detail()?.batch.id;
    if (!id) {
      return;
    }
    const tokens = this.orderIdsText
      .split(/[,\s]+/)
      .map((value) => value.trim())
      .filter(Boolean);
    if (!tokens.length) {
      this.error.set('Enter internal order numbers or order ids');
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.message.set(null);
    try {
      const orderIds: string[] = [];
      for (const token of tokens) {
        orderIds.push(await this.resolveOrderId(token));
      }
      this.detail.set(await this.orderOps.addOrders(id, orderIds));
      this.orderIdsText = '';
      this.message.set(`Added ${orderIds.length} order(s)`);
    } catch {
      this.error.set('Could not add orders (use order number or id; check warehouse compatibility)');
    } finally {
      this.busy.set(false);
    }
  }

  async remove(orderId: string): Promise<void> {
    const id = this.detail()?.batch.id;
    if (!id || !confirm('Remove order from batch?')) {
      return;
    }
    this.busy.set(true);
    try {
      this.detail.set(await this.orderOps.removeOrder(id, orderId));
    } catch {
      this.error.set('Could not remove order');
    } finally {
      this.busy.set(false);
    }
  }

  async start(): Promise<void> {
    await this.mutate((id) => this.orderOps.startBatch(id));
  }

  async complete(): Promise<void> {
    await this.mutate((id) => this.orderOps.completeBatch(id));
  }

  async cancel(): Promise<void> {
    if (!confirm('Cancel this batch?')) {
      return;
    }
    await this.mutate((id) => this.orderOps.cancelBatch(id));
  }

  async loadPicklist(): Promise<void> {
    const id = this.detail()?.batch.id;
    if (!id) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      this.picklist.set(await this.orderOps.picklist(id));
    } catch {
      this.error.set('Could not generate picklist');
    } finally {
      this.busy.set(false);
    }
  }

  async printPicklist(): Promise<void> {
    const id = this.detail()?.batch.id;
    if (!id) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.message.set(null);
    try {
      const html = await this.orderOps.picklistHtml(id);
      const popup = window.open('', '_blank', 'noopener,noreferrer');
      if (!popup) {
        this.error.set('Pop-up blocked — allow pop-ups to print the picklist');
        return;
      }
      popup.document.open();
      popup.document.write(html);
      popup.document.close();
      popup.focus();
      popup.print();
      this.message.set('Picklist opened for printing');
    } catch {
      this.error.set('Could not load printable picklist');
    } finally {
      this.busy.set(false);
    }
  }

  private async resolveOrderId(token: string): Promise<string> {
    const uuidLike =
      /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(token);
    if (uuidLike) {
      return token;
    }
    const page = await this.orders.list({ q: token }, 0, 5);
    const exact = page.items.find(
      (item) =>
        item.internalOrderNumber === token ||
        item.externalOrderId === token ||
        item.id === token,
    );
    if (exact) {
      return exact.id;
    }
    if (page.items.length === 1) {
      return page.items[0].id;
    }
    throw new Error('Order not found');
  }

  private async mutate(work: (id: string) => Promise<unknown>): Promise<void> {
    const id = this.detail()?.batch.id;
    if (!id) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.message.set(null);
    try {
      await work(id);
      await this.reload();
    } catch (error) {
      this.error.set(parseApiError(error, 'Batch action failed').message);
    } finally {
      this.busy.set(false);
    }
  }
}
