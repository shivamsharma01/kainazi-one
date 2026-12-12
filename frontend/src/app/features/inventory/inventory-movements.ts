import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { InventoryMovementPage, InventoryMovementType } from './inventory.models';
import { InventoryService } from './inventory.service';
import { Alert, EmptyState, LoadingBlock, PageHeader } from '../../shared';

@Component({
  selector: 'app-inventory-movements',
  imports: [FormsModule, RouterLink, Alert, EmptyState, LoadingBlock, PageHeader],
  templateUrl: './inventory-movements.html',
  styleUrl: './inventory.scss',
})
export class InventoryMovementsPage implements OnInit {
  skuId = '';
  warehouseId = '';
  referenceId = '';
  movementType: InventoryMovementType | '' = '';
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly page = signal<InventoryMovementPage | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly inventory: InventoryService,
    private readonly route: ActivatedRoute,
    private readonly router: Router,
  ) {}

  ngOnInit(): void {
    this.route.queryParamMap.subscribe((params) => {
      this.skuId = params.get('skuId') ?? '';
      this.warehouseId = params.get('warehouseId') ?? '';
      this.referenceId = params.get('referenceId') ?? '';
      this.movementType = (params.get('movementType') as InventoryMovementType | null) ?? '';
      void this.load();
    });
  }

  async load(page = 0): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      this.page.set(
        await this.inventory.listMovements(
          {
            skuId: this.skuId || undefined,
            warehouseId: this.warehouseId || undefined,
            movementType: this.movementType || undefined,
            referenceId: this.referenceId || undefined,
          },
          page,
          20,
        ),
      );
    } catch {
      this.error.set('Could not load movement history');
    } finally {
      this.loading.set(false);
    }
  }

  async search(): Promise<void> {
    await this.router.navigate(['/inventory/movements'], {
      queryParams: {
        skuId: this.skuId || null,
        warehouseId: this.warehouseId || null,
        movementType: this.movementType || null,
        referenceId: this.referenceId || null,
      },
    });
  }
}
