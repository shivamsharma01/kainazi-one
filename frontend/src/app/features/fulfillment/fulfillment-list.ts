import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { FulfillmentPage, FulfillmentStatus } from './fulfillment.models';
import { FulfillmentService } from './fulfillment.service';
import { Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge } from '../../shared';

@Component({
  selector: 'app-fulfillment-list',
  imports: [FormsModule, RouterLink, Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge],
  templateUrl: './fulfillment-list.html',
  styleUrl: './fulfillment.scss',
})
export class FulfillmentListPage implements OnInit {
  q = '';
  statusFilter: FulfillmentStatus | '' = '';
  orderId = '';
  warehouseId = '';
  createOrderId = '';
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);
  readonly page = signal<FulfillmentPage | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly fulfillments: FulfillmentService,
    private readonly route: ActivatedRoute,
    private readonly router: Router,
  ) {}

  ngOnInit(): void {
    const orderId = this.route.snapshot.queryParamMap.get('orderId');
    if (orderId) {
      this.orderId = orderId;
      this.createOrderId = orderId;
    }
    void this.load();
  }

  async load(page = 0): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      this.page.set(
        await this.fulfillments.list(
          {
            q: this.q,
            status: this.statusFilter,
            orderId: this.orderId || undefined,
            warehouseId: this.warehouseId || undefined,
          },
          page,
          20,
        ),
      );
    } catch {
      this.error.set('Could not load fulfillments');
    } finally {
      this.loading.set(false);
    }
  }

  async search(): Promise<void> {
    await this.load(0);
  }

  async createFromOrder(): Promise<void> {
    if (!this.createOrderId.trim()) {
      this.error.set('Enter a confirmed order id');
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.message.set(null);
    try {
      const created = await this.fulfillments.create(this.createOrderId.trim());
      this.message.set(`Created ${created.fulfillmentNumber}`);
      await this.router.navigate(['/fulfillment', created.id]);
    } catch {
      this.error.set('Could not create fulfillment for that order');
    } finally {
      this.busy.set(false);
    }
  }
}
