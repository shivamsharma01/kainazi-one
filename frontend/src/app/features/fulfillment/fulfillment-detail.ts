import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { parseApiError } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import { FulfillmentDetail, StatusHistoryEntry } from './fulfillment.models';
import { FulfillmentService } from './fulfillment.service';
import { Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge } from '../../shared';

@Component({
  selector: 'app-fulfillment-detail',
  imports: [FormsModule, RouterLink, Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge],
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
  /** Per-package dispatch drafts — never shared across parcels. */
  packageDispatchDrafts: Record<string, { carrierName: string; trackingNumber: string }> = {};
  readonly detail = signal<FulfillmentDetail | null>(null);
  readonly history = signal<StatusHistoryEntry[]>([]);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);
  /** Mutation succeeded but a follow-up reload failed. */
  readonly refreshWarning = signal<string | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly fulfillments: FulfillmentService,
    private readonly route: ActivatedRoute,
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
        if (this.pickQuantities[task.id] === undefined) {
          this.pickQuantities[task.id] = String(task.pickedQuantity || task.requestedQuantity);
        }
      }
      for (const pkg of detail.packages) {
        if (!this.packageDispatchDrafts[pkg.id]) {
          this.packageDispatchDrafts[pkg.id] = { carrierName: '', trackingNumber: '' };
        }
      }
      if (!this.selectedPackageId && detail.packages.length) {
        this.selectedPackageId = detail.packages[0].id;
      }
    } catch (error) {
      this.error.set(parseApiError(error, 'Could not load fulfillment').message);
      this.detail.set(null);
    } finally {
      this.loading.set(false);
    }
  }

  draftFor(packageId: string): { carrierName: string; trackingNumber: string } {
    if (!this.packageDispatchDrafts[packageId]) {
      this.packageDispatchDrafts[packageId] = { carrierName: '', trackingNumber: '' };
    }
    return this.packageDispatchDrafts[packageId];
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

  remainingPick(taskId: string): number {
    const task = this.detail()?.pickTasks.find((entry) => entry.id === taskId);
    if (!task) {
      return 0;
    }
    return Math.max(0, task.requestedQuantity - task.pickedQuantity);
  }

  async recordPick(taskId: string): Promise<void> {
    const quantity = this.parsePickQuantity(taskId);
    if (quantity === null) {
      return;
    }
    const task = this.detail()?.pickTasks.find((entry) => entry.id === taskId);
    if (task && quantity > task.requestedQuantity) {
      this.error.set(`Picked quantity cannot exceed requested (${task.requestedQuantity})`);
      return;
    }
    if (task && quantity < task.requestedQuantity) {
      if (
        !confirm(
          `Short pick: record ${quantity} of ${task.requestedQuantity}? Unpicked quantity is released for a later wave.`,
        )
      ) {
        return;
      }
    }
    await this.run(async () => {
      await this.fulfillments.pick(taskId, quantity);
      this.message.set(`Pick quantity saved: ${quantity}`);
    });
  }

  /**
   * Persists the currently displayed draft quantity, then completes.
   * Never completes using only previously saved server state when the UI shows a different value.
   */
  async completePick(taskId: string): Promise<void> {
    const quantity = this.parsePickQuantity(taskId);
    if (quantity === null) {
      return;
    }
    const task = this.detail()?.pickTasks.find((entry) => entry.id === taskId);
    if (!task) {
      this.error.set('Pick task not found');
      return;
    }
    if (quantity > task.requestedQuantity) {
      this.error.set(`Picked quantity cannot exceed requested (${task.requestedQuantity})`);
      return;
    }
    if (quantity < task.requestedQuantity) {
      if (
        !confirm(
          `Complete short pick with ${quantity} of ${task.requestedQuantity}? Unpicked quantity is released for a later wave.`,
        )
      ) {
        return;
      }
    }
    await this.run(async () => {
      await this.fulfillments.pick(taskId, quantity);
      const result = await this.fulfillments.completePick(taskId);
      this.message.set(
        result.status === 'SHORT'
          ? `Pick completed as short pick (${quantity} of ${task.requestedQuantity})`
          : `Pick completed (${quantity})`,
      );
    });
  }

  async createPackage(): Promise<void> {
    await this.run(async () => {
      const created = await this.fulfillments.createPackage(this.detail()!.id, {
        packageReference: this.packageReference.trim() || undefined,
        weightKg: this.weightKg ? Number(this.weightKg) : undefined,
      });
      this.selectedPackageId = created.id;
      this.packageDispatchDrafts[created.id] = { carrierName: '', trackingNumber: '' };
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
    const draft = this.draftFor(packageId);
    if (!confirm(`Dispatch package ${packageId}? Inventory will be deducted.`)) {
      return;
    }
    await this.run(async () => {
      const shipment = await this.fulfillments.dispatch(
        packageId,
        draft.carrierName.trim() || undefined,
        draft.trackingNumber.trim() || undefined,
      );
      this.message.set(`Dispatched as ${shipment.shipmentReference}`);
      this.packageDispatchDrafts[packageId] = { carrierName: '', trackingNumber: '' };
    });
  }

  private parsePickQuantity(taskId: string): number | null {
    const raw = this.pickQuantities[taskId];
    const quantity = Number(raw);
    if (!Number.isInteger(quantity) || quantity < 0) {
      this.error.set('Enter a valid picked quantity (whole number, zero or greater)');
      return null;
    }
    return quantity;
  }

  private async run(work: () => Promise<void>): Promise<void> {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.message.set(null);
    this.refreshWarning.set(null);
    try {
      await work();
      try {
        await this.reload();
      } catch {
        this.refreshWarning.set('Action saved, but the screen could not refresh. Use Reload.');
      }
    } catch (error) {
      this.error.set(parseApiError(error, 'Fulfillment action failed').message);
    } finally {
      this.busy.set(false);
    }
  }
}
