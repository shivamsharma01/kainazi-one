import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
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
  orderId = '';
  readonly page = signal<ExceptionPage | null>(null);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly orderOps: OrderOpsService,
    private readonly route: ActivatedRoute,
  ) {}

  ngOnInit(): void {
    this.orderId = this.route.snapshot.queryParamMap.get('orderId') || '';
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
          { status: this.statusFilter, orderId: this.orderId || undefined },
          page,
          20,
        ),
      );
    } catch {
      this.error.set('Could not load exceptions');
    } finally {
      this.loading.set(false);
    }
  }

  async resolve(id: string): Promise<void> {
    if (!confirm('Resolve this exception?')) {
      return;
    }
    this.busy.set(true);
    try {
      await this.orderOps.resolveException(id, 'Resolved from queue');
      await this.load(this.page()?.page ?? 0);
    } catch {
      this.error.set('Could not resolve exception');
    } finally {
      this.busy.set(false);
    }
  }
}
