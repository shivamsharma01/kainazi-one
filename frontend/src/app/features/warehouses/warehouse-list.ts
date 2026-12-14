import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { parseApiError } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import { Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge } from '../../shared';
import { WarehousePage, WarehouseStatus } from './warehouse.models';
import { WarehouseService } from './warehouse.service';

@Component({
  selector: 'app-warehouse-list',
  imports: [FormsModule, RouterLink, Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge],
  templateUrl: './warehouse-list.html',
  styleUrl: './warehouses.scss',
})
export class WarehouseListPage implements OnInit {
  query = '';
  statusFilter: WarehouseStatus | '' = '';
  appliedQuery = '';
  appliedStatus: WarehouseStatus | '' = '';
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly page = signal<WarehousePage | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly warehouses: WarehouseService,
  ) {}

  ngOnInit(): void {
    void this.load();
  }

  hasAppliedFilter(): boolean {
    return this.appliedQuery.trim().length > 0 || this.appliedStatus !== '';
  }

  appliedFilterLabel(): string {
    const parts: string[] = [];
    if (this.appliedQuery.trim()) {
      parts.push(`search “${this.appliedQuery.trim()}”`);
    }
    if (this.appliedStatus) {
      parts.push(`status ${this.appliedStatus}`);
    }
    return parts.length ? parts.join(' · ') : 'No filters';
  }

  async load(page = 0): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      this.page.set(await this.warehouses.list(this.query, this.statusFilter, page, 20));
      this.appliedQuery = this.query.trim();
      this.appliedStatus = this.statusFilter;
    } catch (error) {
      this.error.set(parseApiError(error, 'Could not load warehouses').message);
      this.page.set(null);
    } finally {
      this.loading.set(false);
    }
  }

  async retry(): Promise<void> {
    await this.load(this.page()?.page ?? 0);
  }

  async search(): Promise<void> {
    await this.load(0);
  }
}
