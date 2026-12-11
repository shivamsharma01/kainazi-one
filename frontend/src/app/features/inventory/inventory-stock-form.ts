import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { Sku } from '../products/product.models';
import { ProductService } from '../products/product.service';
import { Warehouse } from '../warehouses/warehouse.models';
import { WarehouseService } from '../warehouses/warehouse.service';
import { adjustFormError, stockMoveFormError } from './inventory-validation';
import { InventoryService } from './inventory.service';

export type StockFormMode = 'receive' | 'issue' | 'adjust';

@Component({
  selector: 'app-inventory-stock-form',
  imports: [FormsModule, RouterLink],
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
  readonly skus = signal<Sku[]>([]);
  readonly warehouses = signal<Warehouse[]>([]);
  readonly error = signal<string | null>(null);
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
      const [skuPage, warehousePage] = await Promise.all([
        this.products.searchSkus('', 0, 100),
        this.warehouseService.list('', 'ACTIVE', 0, 100),
      ]);
      this.skus.set(skuPage.items.filter((sku) => sku.status === 'ACTIVE'));
      this.warehouses.set(warehousePage.items);
    } catch {
      this.error.set('Could not load SKUs or warehouses');
    } finally {
      this.loading.set(false);
    }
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

  async submit(): Promise<void> {
    const formValue = {
      skuId: this.skuId,
      warehouseId: this.warehouseId,
      quantity: this.quantity,
      reason: this.reason,
      referenceId: this.referenceId,
      direction: this.direction,
    };
    const validation =
      this.mode === 'adjust' ? adjustFormError(formValue) : stockMoveFormError(formValue);
    if (validation) {
      this.error.set(validation);
      return;
    }

    const quantity = Number(this.quantity);
    const confirmMessage =
      this.mode === 'receive'
        ? `Receive ${quantity} units into inventory?`
        : this.mode === 'issue'
          ? `Issue ${quantity} units from inventory?`
          : `Apply ${this.direction === 'ADJUSTMENT_IN' ? 'increase' : 'decrease'} of ${quantity}?`;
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
      const apiError = error as HttpErrorResponse;
      this.error.set(apiError.error?.error || 'Could not update inventory');
    } finally {
      this.busy.set(false);
    }
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }
}
