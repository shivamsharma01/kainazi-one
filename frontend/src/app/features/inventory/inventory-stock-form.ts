import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { parseApiError } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import { Alert, LoadingBlock, PageHeader } from '../../shared';
import { Sku } from '../products/product.models';
import { ProductService } from '../products/product.service';
import { Warehouse } from '../warehouses/warehouse.models';
import { WarehouseService } from '../warehouses/warehouse.service';
import {
  adjustFormErrors,
  StockFieldErrors,
  stockMoveFormErrors,
} from './inventory-validation';
import { InventoryService } from './inventory.service';

export type StockFormMode = 'receive' | 'issue' | 'adjust';

@Component({
  selector: 'app-inventory-stock-form',
  imports: [FormsModule, RouterLink, Alert, LoadingBlock, PageHeader],
  templateUrl: './inventory-stock-form.html',
  styleUrl: './inventory.scss',
})
export class InventoryStockFormPage implements OnInit {
  mode: StockFormMode = 'receive';
  skuId = '';
  warehouseId = '';
  quantity = '';
  reason = '';
  referenceId = '';
  direction: 'ADJUSTMENT_IN' | 'ADJUSTMENT_OUT' | '' = '';
  skuSearch = '';
  warehouseSearch = '';
  readonly skus = signal<Sku[]>([]);
  readonly warehouses = signal<Warehouse[]>([]);
  readonly skuTotal = signal(0);
  readonly warehouseTotal = signal(0);
  readonly error = signal<string | null>(null);
  readonly fieldErrors = signal<StockFieldErrors>({});
  readonly busy = signal(false);
  readonly loading = signal(true);

  constructor(
    readonly auth: AuthService,
    private readonly inventory: InventoryService,
    private readonly products: ProductService,
    private readonly warehouseService: WarehouseService,
    private readonly route: ActivatedRoute,
    private readonly router: Router,
  ) {}

  async ngOnInit(): Promise<void> {
    const path = this.route.snapshot.routeConfig?.path ?? 'receive';
    this.mode = path as StockFormMode;
    this.skuId = this.route.snapshot.queryParamMap.get('skuId') ?? '';
    this.warehouseId = this.route.snapshot.queryParamMap.get('warehouseId') ?? '';
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      await Promise.all([this.refreshSkus(), this.refreshWarehouses()]);
    } catch {
      this.error.set('Could not load SKUs or warehouses');
    } finally {
      this.loading.set(false);
    }
  }

  async refreshSkus(): Promise<void> {
    const page = await this.products.searchSkus(this.skuSearch.trim(), 0, 50);
    this.skus.set(page.items.filter((sku) => sku.status === 'ACTIVE'));
    this.skuTotal.set(page.totalItems);
  }

  async refreshWarehouses(): Promise<void> {
    const page = await this.warehouseService.list(this.warehouseSearch.trim(), 'ACTIVE', 0, 50);
    this.warehouses.set(page.items);
    this.warehouseTotal.set(page.totalItems);
  }

  heading(): string {
    if (this.mode === 'receive') {
      return 'Receive stock';
    }
    if (this.mode === 'issue') {
      return 'Issue stock';
    }
    return 'Adjust stock';
  }

  fieldError(name: string): string | null {
    return this.fieldErrors()[name] ?? null;
  }

  selectedSkuLabel(): string {
    return this.skus().find((sku) => sku.id === this.skuId)?.sellerSkuCode || this.skuId || 'SKU';
  }

  selectedWarehouseLabel(): string {
    const warehouse = this.warehouses().find((row) => row.id === this.warehouseId);
    return warehouse ? `${warehouse.code} (${warehouse.name})` : this.warehouseId || 'warehouse';
  }

  async submit(): Promise<void> {
    const formValue = {
      skuId: this.skuId,
      warehouseId: this.warehouseId,
      quantity: this.quantity,
      reason: this.reason,
      referenceId: this.referenceId,
      direction: this.direction,
    };
    const errors = this.mode === 'adjust' ? adjustFormErrors(formValue) : stockMoveFormErrors(formValue);
    this.fieldErrors.set(errors);
    if (Object.keys(errors).length) {
      this.error.set('Fix the highlighted fields before continuing');
      const first = Object.keys(errors)[0];
      if (first && typeof document !== 'undefined') {
        document.querySelector<HTMLElement>(`[name="${first}"]`)?.focus();
      }
      return;
    }

    const quantity = Number(this.quantity);
    const skuLabel = this.selectedSkuLabel();
    const warehouseLabel = this.selectedWarehouseLabel();
    const confirmMessage =
      this.mode === 'receive'
        ? `Receive ${quantity} units of ${skuLabel} into ${warehouseLabel}?`
        : this.mode === 'issue'
          ? `Issue ${quantity} units of ${skuLabel} from ${warehouseLabel}?`
          : `Apply ${this.direction === 'ADJUSTMENT_IN' ? 'increase' : 'decrease'} of ${quantity} for ${skuLabel} at ${warehouseLabel}?`;
    if (!confirm(confirmMessage)) {
      return;
    }

    this.busy.set(true);
    this.error.set(null);
    try {
      const reason = this.reason.trim() || undefined;
      const referenceId = this.referenceId.trim() || undefined;
      const payload = {
        skuId: this.skuId,
        warehouseId: this.warehouseId,
        quantity,
        reason,
        referenceId,
      };
      if (this.mode === 'receive') {
        await this.inventory.receive(payload);
      } else if (this.mode === 'issue') {
        await this.inventory.issue(payload);
      } else {
        await this.inventory.adjust({
          ...payload,
          direction: this.direction as 'ADJUSTMENT_IN' | 'ADJUSTMENT_OUT',
          reason: this.reason.trim(),
        });
      }
      await this.router.navigate(['/inventory'], {
        queryParams: { skuId: this.skuId, warehouseId: this.warehouseId },
      });
    } catch (error) {
      const parsed = parseApiError(error, 'Could not update inventory');
      this.error.set(parsed.message);
      if (parsed.fieldErrors.length) {
        const mapped: StockFieldErrors = {};
        for (const field of parsed.fieldErrors) {
          mapped[field.field] = field.message;
        }
        this.fieldErrors.set(mapped);
      }
    } finally {
      this.busy.set(false);
    }
  }
}
