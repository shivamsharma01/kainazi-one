import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { FulfillmentDetail, StatusHistoryEntry } from './fulfillment.models';
import { FulfillmentService } from './fulfillment.service';

@Component({
  selector: 'app-fulfillment-detail',
  imports: [FormsModule, RouterLink],
  templateUrl: './fulfillment-detail.html',
  styleUrl: './fulfillment.scss',
})
export class FulfillmentDetailPage implements OnInit {
  warehouseFilter = '';
  pickQuantities: Record<string, string> = {};
  packageReference = '';
  weightKg = '';
  packageItemId = '';
  packageItemQty = '1';
  selectedPackageId = '';
  carrierName = '';
  trackingNumber = '';
  readonly detail = signal<FulfillmentDetail | null>(null);
  readonly history = signal<StatusHistoryEntry[]>([]);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly fulfillments: FulfillmentService,
    private readonly route: ActivatedRoute,
    private readonly router: Router,
  ) {}

  async ngOnInit(): Promise<void> {
    if (!this.auth.user()) {
      await this.auth.loadMe();
    }
    await this.reload();
  }

  async reload(): Promise<void> {
    const id = this.route.snapshot.paramMap.get('id');
    if (!id) {
      this.error.set('Fulfillment not found');
      this.loading.set(false);
      return;
    }
    this.loading.set(true);
    this.error.set(null);
    try {
      const detail = await this.fulfillments.get(id);
      this.detail.set(detail);
      this.history.set(await this.fulfillments.history(id));
      for (const task of detail.pickTasks) {
        this.pickQuantities[task.id] = String(task.pickedQuantity || task.requestedQuantity);
      }
      if (!this.selectedPackageId && detail.packages.length) {
        this.selectedPackageId = detail.packages[0].id;
      }
    } catch {
      this.error.set('Could not load fulfillment');
      this.detail.set(null);
    } finally {
      this.loading.set(false);
    }
  }

  filteredTasks() {
    const detail = this.detail();
    if (!detail) {
      return [];
    }
    if (!this.warehouseFilter.trim()) {
      return detail.pickTasks;
    }
    return detail.pickTasks.filter((task) => task.warehouseId === this.warehouseFilter.trim());
  }

  async recordPick(taskId: string): Promise<void> {
    const quantity = Number(this.pickQuantities[taskId]);
    if (!Number.isInteger(quantity) || quantity < 0) {
      this.error.set('Enter a valid picked quantity');
      return;
    }
    const task = this.detail()?.pickTasks.find((entry) => entry.id === taskId);
    if (task && quantity < task.requestedQuantity) {
      if (!confirm(`Short pick: record ${quantity} of ${task.requestedQuantity}? Unpicked reserved stock stays reserved.`)) {
        return;
      }
    }
    await this.run(async () => {
      await this.fulfillments.pick(taskId, quantity);
      this.message.set('Pick quantity saved');
    });
  }

  async completePick(taskId: string): Promise<void> {
    await this.run(async () => {
      const result = await this.fulfillments.completePick(taskId);
      this.message.set(result.status === 'SHORT' ? 'Pick completed as short pick' : 'Pick completed');
    });
  }

  async createPackage(): Promise<void> {
    await this.run(async () => {
      const created = await this.fulfillments.createPackage(this.detail()!.id, {
        packageReference: this.packageReference.trim() || undefined,
        weightKg: this.weightKg ? Number(this.weightKg) : undefined,
      });
      this.selectedPackageId = created.id;
      this.message.set(`Created package ${created.packageReference}`);
      this.packageReference = '';
      this.weightKg = '';
    });
  }

  async addPackageItem(): Promise<void> {
    if (!this.selectedPackageId || !this.packageItemId) {
      this.error.set('Choose a package and fulfillment item');
      return;
    }
    const quantity = Number(this.packageItemQty);
    if (!Number.isInteger(quantity) || quantity < 1) {
      this.error.set('Package quantity must be at least 1');
      return;
    }
    await this.run(async () => {
      await this.fulfillments.addPackageItem(this.selectedPackageId, this.packageItemId, quantity);
      this.message.set('Item added to package');
    });
  }

  async pack(packageId: string): Promise<void> {
    await this.run(async () => {
      await this.fulfillments.pack(packageId);
      this.message.set('Package marked packed');
    });
  }

  async dispatch(packageId: string): Promise<void> {
    if (!confirm('Dispatch this package? Inventory will be deducted.')) {
      return;
    }
    await this.run(async () => {
      const shipment = await this.fulfillments.dispatch(
        packageId,
        this.carrierName.trim() || undefined,
        this.trackingNumber.trim() || undefined,
      );
      this.message.set(`Dispatched as ${shipment.shipmentReference}`);
    });
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }

  private async run(work: () => Promise<void>): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    this.message.set(null);
    try {
      await work();
      await this.reload();
    } catch (error) {
      const apiError = error as HttpErrorResponse;
      this.error.set(apiError.error?.error || 'Fulfillment action failed');
    } finally {
      this.busy.set(false);
    }
  }
}
