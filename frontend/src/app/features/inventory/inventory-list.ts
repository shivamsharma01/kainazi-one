import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { parseApiError } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import { ProductService } from '../products/product.service';
import { WarehouseService } from '../warehouses/warehouse.service';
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
  /** Seller SKU code or UUID. */
  skuQuery = '';
  /** Warehouse code/name or UUID. */
  warehouseQuery = '';
  appliedSkuLabel = '';
  appliedWarehouseLabel = '';
  private resolvedSkuId = '';
  private resolvedWarehouseId = '';
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly page = signal<InventoryBalancePage | null>(null);
  readonly title = signal('Inventory');

  constructor(
    readonly auth: AuthService,
    private readonly inventory: InventoryService,
    private readonly products: ProductService,
    private readonly warehouses: WarehouseService,
    private readonly route: ActivatedRoute,
    private readonly router: Router,
  ) {}

  ngOnInit(): void {
    this.route.paramMap.subscribe((params) => {
      const pathSkuId = params.get('skuId');
      const pathWarehouseId = params.get('warehouseId');
      if (pathSkuId) {
        this.skuQuery = pathSkuId;
      }
      if (pathWarehouseId) {
        this.warehouseQuery = pathWarehouseId;
      }
      void this.load();
    });
    this.route.queryParamMap.subscribe((params) => {
      if (!this.route.snapshot.paramMap.get('skuId')) {
        this.skuQuery = params.get('sku') ?? params.get('skuId') ?? '';
      }
      if (!this.route.snapshot.paramMap.get('warehouseId')) {
        this.warehouseQuery = params.get('warehouse') ?? params.get('warehouseId') ?? '';
      }
      void this.load();
    });
  }

  appliedFilterLabel(): string {
    const parts: string[] = [];
    if (this.appliedSkuLabel) {
      parts.push(`SKU ${this.appliedSkuLabel}`);
    }
    if (this.appliedWarehouseLabel) {
      parts.push(`Warehouse ${this.appliedWarehouseLabel}`);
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
      const skuId = await this.resolveSkuId(this.skuQuery);
      const warehouseId = await this.resolveWarehouseId(this.warehouseQuery);
      this.resolvedSkuId = skuId;
      this.resolvedWarehouseId = warehouseId;
      this.applyTitle();
      const result = await this.inventory.listBalances(
        {
          skuId: skuId || undefined,
          warehouseId: warehouseId || undefined,
        },
        page,
        20,
      );
      this.page.set(result);
      this.appliedSkuLabel = this.skuQuery.trim();
      this.appliedWarehouseLabel = this.warehouseQuery.trim();
    } catch (error) {
      const message =
        error instanceof Error && error.message
          ? error.message
          : parseApiError(error, 'Could not load inventory balances').message;
      this.error.set(message);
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
        sku: this.skuQuery.trim() || null,
        warehouse: this.warehouseQuery.trim() || null,
      },
    });
  }

  private applyTitle(): void {
    if (this.resolvedSkuId && this.resolvedWarehouseId) {
      this.title.set('SKU + warehouse balance');
    } else if (this.resolvedSkuId) {
      this.title.set('SKU inventory');
    } else if (this.resolvedWarehouseId) {
      this.title.set('Warehouse inventory');
    } else {
      this.title.set('Inventory');
    }
  }

  private async resolveSkuId(raw: string): Promise<string> {
    const token = raw.trim();
    if (!token) {
      return '';
    }
    if (isUuid(token)) {
      return token;
    }
    const page = await this.products.searchSkus(token, 0, 20);
    const exact = page.items.find((sku) => sku.sellerSkuCode.toLowerCase() === token.toLowerCase());
    if (exact) {
      return exact.id;
    }
    if (page.items.length === 1) {
      return page.items[0].id;
    }
    if (page.totalItems === 0) {
      throw new Error(`No SKU matches “${token}”`);
    }
    throw new Error(`Multiple SKUs match “${token}” — use the full seller SKU code`);
  }

  private async resolveWarehouseId(raw: string): Promise<string> {
    const token = raw.trim();
    if (!token) {
      return '';
    }
    if (isUuid(token)) {
      return token;
    }
    const page = await this.warehouses.list(token, 'ACTIVE', 0, 20);
    const exact = page.items.find(
      (wh) => wh.code.toLowerCase() === token.toLowerCase() || wh.name.toLowerCase() === token.toLowerCase(),
    );
    if (exact) {
      return exact.id;
    }
    if (page.items.length === 1) {
      return page.items[0].id;
    }
    if (page.totalItems === 0) {
      throw new Error(`No warehouse matches “${token}”`);
    }
    throw new Error(`Multiple warehouses match “${token}” — use the warehouse code`);
  }
}

function isUuid(value: string): boolean {
  return /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(value);
}
