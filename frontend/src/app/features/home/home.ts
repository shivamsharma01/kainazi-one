import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { parseApiError } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import { Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge } from '../../shared';
import { WorkQueueItem } from '../orders/order.models';
import { OrderOpsService } from '../orders/order-ops.service';

@Component({
  selector: 'app-home',
  imports: [FormsModule, RouterLink, Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge],
  templateUrl: './home.html',
  styleUrl: './home.scss',
})
export class HomePage implements OnInit {
  memberEmail = '';
  memberName = '';
  memberPassword = '';
  readonly message = signal<string | null>(null);
  readonly error = signal<string | null>(null);
  readonly queuesLoading = signal(true);
  readonly queuesError = signal<string | null>(null);
  readonly queues = signal<WorkQueueItem[]>([]);

  constructor(
    readonly auth: AuthService,
    private readonly orderOps: OrderOpsService,
  ) {}

  ngOnInit(): void {
    void this.bootstrap();
  }

  private async bootstrap(): Promise<void> {
    try {
      await this.auth.loadMe();
    } catch {
      this.error.set('Could not load the current user');
      this.queuesLoading.set(false);
      return;
    }
    await this.loadQueues();
  }

  async loadQueues(): Promise<void> {
    this.queuesLoading.set(true);
    this.queuesError.set(null);
    try {
      const response = await this.orderOps.workQueues();
      this.queues.set(response.queues);
    } catch (error) {
      this.queues.set([]);
      this.queuesError.set(parseApiError(error, 'Could not load work queues').message);
    } finally {
      this.queuesLoading.set(false);
    }
  }

  queuePath(href: string): string {
    return href.split('?')[0] || href;
  }

  queueQueryParams(href: string): Record<string, string> {
    const query = href.includes('?') ? href.split('?')[1] : '';
    const params: Record<string, string> = {};
    if (!query) {
      return params;
    }
    for (const part of query.split('&')) {
      const [key, value] = part.split('=');
      if (key) {
        params[key] = decodeURIComponent(value || '');
      }
    }
    return params;
  }

  async addMember(): Promise<void> {
    this.message.set(null);
    this.error.set(null);
    try {
      const created = await this.auth.createMember({
        email: this.memberEmail.trim(),
        displayName: this.memberName.trim(),
        password: this.memberPassword,
      });
      this.message.set(`Added ${created.displayName} as a member`);
      this.memberEmail = '';
      this.memberName = '';
      this.memberPassword = '';
    } catch (error) {
      this.error.set(parseApiError(error, 'Could not add that member').message);
    }
  }
}
