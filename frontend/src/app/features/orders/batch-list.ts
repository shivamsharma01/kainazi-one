import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { parseApiError } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import { Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge } from '../../shared';
import { Warehouse } from '../warehouses/warehouse.models';
import { WarehouseService } from '../warehouses/warehouse.service';
import { BatchPage, BatchStatus } from './order.models';
import { OrderOpsService } from './order-ops.service';

@Component({
  selector: 'app-batch-list',
  imports: [FormsModule, RouterLink, PageHeader, StatusBadge, Alert, EmptyState, LoadingBlock],
  templateUrl: './batch-list.html',
  styleUrl: './orders.scss',
})
export class BatchListPage implements OnInit {
  statusFilter: BatchStatus | '' = '';
  appliedStatus: BatchStatus | '' = '';
  warehouseId = '';
  readonly warehouses = signal<Warehouse[]>([]);
  readonly page = signal<BatchPage | null>(null);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly orderOps: OrderOpsService,
    private readonly warehousesApi: WarehouseService,
    private readonly router: Router,
  ) {}

  ngOnInit(): void {
    void this.bootstrap();
  }

  async bootstrap(): Promise<void> {
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      this.warehouses.set((await this.warehousesApi.list('', 'ACTIVE', 0, 100)).items);
    } catch (error) {
      this.error.set(parseApiError(error, 'Could not load warehouses').message);
    }
    await this.load();
  }

  async load(page = 0): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      this.page.set(await this.orderOps.listBatches(this.statusFilter, page, 20));
      this.appliedStatus = this.statusFilter;
    } catch (error) {
      this.error.set(parseApiError(error, 'Could not load batches').message);
      this.page.set(null);
    } finally {
      this.loading.set(false);
    }
  }

  async applyStatusFilter(): Promise<void> {
    await this.load(0);
  }

  async create(): Promise<void> {
    if (!this.warehouseId) {
      this.error.set('Select a warehouse');
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      const batch = await this.orderOps.createBatch(this.warehouseId);
      await this.router.navigateByUrl(`/order-ops/batches/${batch.id}`);
    } catch (error) {
      this.error.set(parseApiError(error, 'Could not create batch').message);
    } finally {
      this.busy.set(false);
    }
  }
}
