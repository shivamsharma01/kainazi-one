import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { BatchDetail, Picklist } from './order.models';
import { OrderOpsService } from './order-ops.service';

@Component({
  selector: 'app-batch-detail',
  imports: [FormsModule, RouterLink],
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

  constructor(
    readonly auth: AuthService,
    private readonly orderOps: OrderOpsService,
    private readonly route: ActivatedRoute,
    private readonly router: Router,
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
    const orderIds = this.orderIdsText
      .split(/[,\s]+/)
      .map((value) => value.trim())
      .filter(Boolean);
    if (!orderIds.length) {
      this.error.set('Enter order ids');
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      this.detail.set(await this.orderOps.addOrders(id, orderIds));
      this.orderIdsText = '';
    } catch {
      this.error.set('Could not add orders (check warehouse compatibility and active membership)');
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
    try {
      this.picklist.set(await this.orderOps.picklist(id));
    } catch {
      this.error.set('Could not generate picklist');
    } finally {
      this.busy.set(false);
    }
  }

  printUrl(): string | null {
    const id = this.detail()?.batch.id;
    return id ? this.orderOps.picklistHtmlUrl(id) : null;
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }

  private async mutate(work: (id: string) => Promise<unknown>): Promise<void> {
    const id = this.detail()?.batch.id;
    if (!id) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      await work(id);
      await this.reload();
    } catch {
      this.error.set('Batch action failed');
    } finally {
      this.busy.set(false);
    }
  }
}
