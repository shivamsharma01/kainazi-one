import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { parseApiError } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import { Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge } from '../../shared';
import { ExceptionPage, ExceptionStatus } from './order.models';
import { OrderOpsService } from './order-ops.service';

@Component({
  selector: 'app-exception-list',
  imports: [FormsModule, RouterLink, PageHeader, StatusBadge, Alert, EmptyState, LoadingBlock],
  templateUrl: './exception-list.html',
  styleUrl: './orders.scss',
})
export class ExceptionListPage implements OnInit {
  statusFilter: ExceptionStatus | '' = 'OPEN';
  typeFilter = '';
  orderId = '';
  readonly page = signal<ExceptionPage | null>(null);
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
    const params = this.route.snapshot.queryParamMap;
    this.orderId = params.get('orderId') || '';
    const status = params.get('status');
    if (status === 'OPEN' || status === 'RESOLVED' || status === '') {
      this.statusFilter = (status as ExceptionStatus | '') || '';
    }
    this.typeFilter = params.get('type') || '';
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
        await this.orderOps.listExceptions(
          {
            status: this.statusFilter,
            orderId: this.orderId || undefined,
            type: this.typeFilter || undefined,
          },
          page,
          20,
        ),
      );
    } catch (error) {
      this.error.set(parseApiError(error, 'Could not load exceptions').message);
      this.page.set(null);
    } finally {
      this.loading.set(false);
    }
  }

  async search(): Promise<void> {
    await this.router.navigate([], {
      relativeTo: this.route,
      queryParams: {
        status: this.statusFilter || null,
        orderId: this.orderId.trim() || null,
        type: this.typeFilter || null,
      },
    });
    await this.load(0);
  }

  async resolve(id: string): Promise<void> {
    if (!confirm('Resolve this exception?')) {
      return;
    }
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.orderOps.resolveException(id, 'Resolved from queue');
      await this.load(this.page()?.page ?? 0);
    } catch (error) {
      this.error.set(parseApiError(error, 'Could not resolve exception').message);
    } finally {
      this.busy.set(false);
    }
  }
}
