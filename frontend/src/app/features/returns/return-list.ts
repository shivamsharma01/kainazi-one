import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { parseApiError } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import {
  RETURN_STATUSES,
  RETURN_TYPES,
  ReturnPage,
  ReturnStatus,
  ReturnType,
} from './returns.models';
import { ReturnsService } from './returns.service';
import { Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge } from '../../shared';

@Component({
  selector: 'app-return-list',
  imports: [FormsModule, RouterLink, Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge],
  templateUrl: './return-list.html',
  styleUrl: './returns.scss',
})
export class ReturnListPage implements OnInit {
  readonly statuses = RETURN_STATUSES;
  readonly types = RETURN_TYPES;
  q = '';
  returnType: ReturnType | '' = '';
  statusFilter: ReturnStatus | '' = '';
  warehouseId = '';
  fromDate = '';
  toDate = '';
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly page = signal<ReturnPage | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly returns: ReturnsService,
  ) {}

  ngOnInit(): void {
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
        await this.returns.list(
          {
            q: this.q,
            returnType: this.returnType,
            status: this.statusFilter,
            warehouseId: this.warehouseId,
            fromDate: this.fromDate,
            toDate: this.toDate,
          },
          page,
          20,
        ),
      );
    } catch (error) {
      this.error.set(parseApiError(error, 'Could not load returns').message);
      this.page.set(null);
    } finally {
      this.loading.set(false);
    }
  }

  async search(): Promise<void> {
    if (this.fromDate && this.toDate && this.fromDate > this.toDate) {
      this.error.set('From date must be on or before to date');
      return;
    }
    await this.load(0);
  }

  async reset(): Promise<void> {
    this.q = '';
    this.returnType = '';
    this.statusFilter = '';
    this.warehouseId = '';
    this.fromDate = '';
    this.toDate = '';
    await this.load(0);
  }
}
