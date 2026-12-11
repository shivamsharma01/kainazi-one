import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { Sku } from '../products/product.models';
import { ProductService } from '../products/product.service';
import { Warehouse } from '../warehouses/warehouse.models';
import { WarehouseService } from '../warehouses/warehouse.service';
import { releaseFormError, reserveFormError } from './inventory-validation';
import { InventoryReservation } from './inventory.models';
import { InventoryService } from './inventory.service';

@Component({
  selector: 'app-inventory-reservations',
  imports: [FormsModule, RouterLink],
  templateUrl: './inventory-reservations.html',
  styleUrl: './inventory.scss',
})
export class InventoryReservationsPage implements OnInit {
  skuId = '';
  warehouseId = '';
  quantity = '';
  referenceId = '';
  reason = '';
  readonly skus = signal<Sku[]>([]);
  readonly warehouses = signal<Warehouse[]>([]);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);
  readonly lastReservation = signal<InventoryReservation | null>(null);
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

  async reserve(): Promise<void> {
    const validation = reserveFormError({
      skuId: this.skuId,
      warehouseId: this.warehouseId,
      quantity: this.quantity,
      referenceId: this.referenceId,
      reason: this.reason,
    });
    if (validation) {
      this.error.set(validation);
      return;
    }
    const quantity = Number(this.quantity);
    if (!confirm(`Reserve ${quantity} units for ${this.referenceId.trim()}?`)) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.message.set(null);
    try {
      const reservation = await this.inventory.reserve({
        skuId: this.skuId,
        warehouseId: this.warehouseId,
        quantity,
        referenceId: this.referenceId.trim(),
        reason: this.reason.trim() || undefined,
      });
      this.lastReservation.set(reservation);
      this.message.set(`Reserved ${reservation.quantity} for ${reservation.referenceId}`);
    } catch (error) {
      const apiError = error as HttpErrorResponse;
      this.error.set(apiError.error?.error || 'Could not reserve stock');
    } finally {
      this.busy.set(false);
    }
  }

  async release(): Promise<void> {
    const validation = releaseFormError({
      skuId: this.skuId,
      warehouseId: this.warehouseId,
      referenceId: this.referenceId,
    });
    if (validation) {
      this.error.set(validation);
      return;
    }
    if (!confirm(`Release reservation ${this.referenceId.trim()}?`)) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.message.set(null);
    try {
      const reservation = await this.inventory.release({
        skuId: this.skuId,
        warehouseId: this.warehouseId,
        referenceId: this.referenceId.trim(),
        reason: this.reason.trim() || undefined,
      });
      this.lastReservation.set(reservation);
      this.message.set(`Released reservation ${reservation.referenceId}`);
    } catch (error) {
      const apiError = error as HttpErrorResponse;
      this.error.set(apiError.error?.error || 'Could not release reservation');
    } finally {
      this.busy.set(false);
    }
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }
}
