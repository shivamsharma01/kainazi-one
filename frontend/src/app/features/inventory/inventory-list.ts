import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { parseApiError } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import { InventoryBalancePage } from './inventory.models';
import { InventoryService } from './inventory.service';
import { Alert, EmptyState, LoadingBlock, PageHeader } from '../../shared';

@Component({
  selector: 'app-inventory-list',
  imports: [FormsModule, RouterLink, Alert, EmptyState, LoadingBlock, PageHeader],
  templateUrl: './inventory-list.html',
  styleUrl: './inventory.scss',
})
export class InventoryListPage implements OnInit {
  skuId = '';
  warehouseId = '';
  /** Last filters that produced a successful page load. */
  appliedSkuId = '';
  appliedWarehouseId = '';
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly page = signal<InventoryBalancePage | null>(null);
  readonly title = signal('Inventory');

  constructor(
    readonly auth: AuthService,
    private readonly inventory: InventoryService,
    private readonly route: ActivatedRoute,
    private readonly router: Router,
  ) {}

  ngOnInit(): void {
    this.route.paramMap.subscribe((params) => {
      const pathSkuId = params.get('skuId');
      const pathWarehouseId = params.get('warehouseId');
      if (pathSkuId) {
        this.skuId = pathSkuId;
      }
      if (pathWarehouseId) {
        this.warehouseId = pathWarehouseId;
      }
      this.applyTitle();
      void this.load();
    });
    this.route.queryParamMap.subscribe((params) => {
      if (!this.route.snapshot.paramMap.get('skuId')) {
        this.skuId = params.get('skuId') ?? '';
      }
      if (!this.route.snapshot.paramMap.get('warehouseId')) {
        this.warehouseId = params.get('warehouseId') ?? '';
      }
      this.applyTitle();
      void this.load();
    });
  }

  private applyTitle(): void {
    if (this.skuId && this.warehouseId) {
      this.title.set('SKU + warehouse balance');
    } else if (this.skuId) {
      this.title.set('SKU inventory');
    } else if (this.warehouseId) {
      this.title.set('Warehouse inventory');
    } else {
      this.title.set('Inventory');
    }
  }

  appliedFilterLabel(): string {
    const parts: string[] = [];
    if (this.appliedSkuId) {
      parts.push(`SKU ${this.appliedSkuId}`);
    }
    if (this.appliedWarehouseId) {
      parts.push(`Warehouse ${this.appliedWarehouseId}`);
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
      const result = await this.inventory.listBalances(
        {
          skuId: this.skuId || undefined,
          warehouseId: this.warehouseId || undefined,
        },
        page,
        20,
      );
      this.page.set(result);
      this.appliedSkuId = this.skuId;
      this.appliedWarehouseId = this.warehouseId;
    } catch (error) {
      this.error.set(parseApiError(error, 'Could not load inventory balances').message);
      // Do not keep previous balances as if they match the latest filters.
      this.page.set(null);
    } finally {
      this.loading.set(false);
    }
  }

  async retry(): Promise<void> {
    await this.load(0);
  }

  async search(): Promise<void> {
    await this.router.navigate(['/inventory'], {
      queryParams: {
        skuId: this.skuId || null,
        warehouseId: this.warehouseId || null,
      },
    });
  }
}
