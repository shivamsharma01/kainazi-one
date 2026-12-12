import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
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

  async load(page = 0): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      this.page.set(
        await this.inventory.listBalances(
          {
            skuId: this.skuId || undefined,
            warehouseId: this.warehouseId || undefined,
          },
          page,
          20,
        ),
      );
    } catch {
      this.error.set('Could not load inventory balances');
    } finally {
      this.loading.set(false);
    }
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
