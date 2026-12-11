import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { CreateReturnItemPayload, Eligibility } from './returns.models';
import { ReturnsService } from './returns.service';

export interface RtoItemRow {
  orderItemId: string;
  quantity: string | number | null;
  reason: string;
}

/** Validates customer return quantities against eligibility. Returns an error message or null. */
export function validateReturnQuantities(
  eligibility: Eligibility,
  quantities: Record<string, string | number | null>,
): { error: string | null; items: CreateReturnItemPayload[] } {
  const items: CreateReturnItemPayload[] = [];
  for (const line of eligibility.items) {
    const raw = String(quantities[line.orderItemId] ?? '').trim();
    if (!raw) {
      continue;
    }
    const quantity = Number(raw);
    if (!Number.isInteger(quantity) || quantity < 0) {
      return { error: 'Quantities must be whole numbers', items: [] };
    }
    if (quantity === 0) {
      continue;
    }
    if (quantity > line.eligibleQuantity) {
      return {
        error: `Quantity ${quantity} exceeds eligible quantity ${line.eligibleQuantity} for item ${line.orderItemId}`,
        items: [],
      };
    }
    items.push({ orderItemId: line.orderItemId, quantity });
  }
  if (!items.length) {
    return { error: 'Select at least one item quantity to return', items: [] };
  }
  return { error: null, items };
}

@Component({
  selector: 'app-return-create',
  imports: [FormsModule, RouterLink],
  templateUrl: './return-create.html',
  styleUrl: './returns.scss',
})
export class ReturnCreatePage implements OnInit {
  readonly rtoMode = signal(false);
  orderId = '';
  shipmentId = '';
  fulfillmentId = '';
  reason = '';
  notes = '';
  quantities: Record<string, string | number | null> = {};
  itemReasons: Record<string, string> = {};
  readonly rtoRows = signal<RtoItemRow[]>([]);
  readonly eligibility = signal<Eligibility | null>(null);
  readonly loadingEligibility = signal(false);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly returns: ReturnsService,
    private readonly route: ActivatedRoute,
    private readonly router: Router,
  ) {}

  async ngOnInit(): Promise<void> {
    this.rtoMode.set(this.route.snapshot.routeConfig?.path === 'returns/rto');
    if (!this.auth.user()) {
      await this.auth.loadMe();
    }
    const query = this.route.snapshot.queryParamMap;
    const orderId = query?.get('orderId');
    const shipmentId = query?.get('shipmentId');
    if (orderId && !this.rtoMode()) {
      this.orderId = orderId;
      await this.loadEligibility();
    }
    if (shipmentId && this.rtoMode()) {
      this.shipmentId = shipmentId;
    }
  }

  async loadEligibility(): Promise<void> {
    const orderId = this.orderId.trim();
    this.error.set(null);
    this.message.set(null);
    if (!orderId) {
      this.error.set('Enter an order id');
      return;
    }
    this.loadingEligibility.set(true);
    try {
      const result = await this.returns.eligibility(orderId);
      this.eligibility.set(result);
      this.quantities = {};
      this.itemReasons = {};
      if (!result.items.some((line) => line.eligibleQuantity > 0)) {
        this.message.set('No dispatched quantity is currently eligible for return on this order.');
      }
    } catch (error) {
      this.eligibility.set(null);
      this.error.set(this.apiMessage(error, 'Could not load return eligibility'));
    } finally {
      this.loadingEligibility.set(false);
    }
  }

  addRtoRow(): void {
    this.rtoRows.update((rows) => [...rows, { orderItemId: '', quantity: '1', reason: '' }]);
  }

  removeRtoRow(index: number): void {
    this.rtoRows.update((rows) => rows.filter((_, i) => i !== index));
  }

  async submitCustomerReturn(): Promise<void> {
    this.error.set(null);
    this.message.set(null);
    const eligibility = this.eligibility();
    if (!eligibility) {
      this.error.set('Load order eligibility first');
      return;
    }
    if (!this.reason.trim()) {
      this.error.set('Reason is required');
      return;
    }
    const checked = validateReturnQuantities(eligibility, this.quantities);
    if (checked.error) {
      this.error.set(checked.error);
      return;
    }
    const items = checked.items.map((item) => ({
      ...item,
      reason: this.itemReasons[item.orderItemId]?.trim() || undefined,
    }));
    await this.submit(async () =>
      this.returns.createCustomerReturn(eligibility.orderId, {
        reason: this.reason.trim(),
        notes: this.notes.trim() || undefined,
        fulfillmentId: this.fulfillmentId.trim() || undefined,
        items,
      }),
    );
  }

  async submitRto(): Promise<void> {
    this.error.set(null);
    this.message.set(null);
    if (!this.shipmentId.trim()) {
      this.error.set('Shipment id is required');
      return;
    }
    if (!this.reason.trim()) {
      this.error.set('Reason is required');
      return;
    }
    const items: CreateReturnItemPayload[] = [];
    for (const row of this.rtoRows()) {
      if (!row.orderItemId.trim() && String(row.quantity ?? '').trim() === '') {
        continue;
      }
      const quantity = Number(row.quantity ?? Number.NaN);
      if (!row.orderItemId.trim() || !Number.isInteger(quantity) || quantity < 1) {
        this.error.set('Each RTO item needs an order item id and a quantity of at least 1');
        return;
      }
      items.push({
        orderItemId: row.orderItemId.trim(),
        quantity,
        reason: row.reason.trim() || undefined,
      });
    }
    await this.submit(async () =>
      this.returns.createRto(this.shipmentId.trim(), {
        reason: this.reason.trim(),
        notes: this.notes.trim() || undefined,
        items: items.length ? items : undefined,
      }),
    );
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }

  private async submit(work: () => Promise<{ id: string; returnNumber: string }>): Promise<void> {
    this.busy.set(true);
    try {
      const created = await work();
      this.message.set(`Created ${created.returnNumber}`);
      await this.router.navigate(['/returns', created.id]);
    } catch (error) {
      this.error.set(this.apiMessage(error, 'Could not create return'));
    } finally {
      this.busy.set(false);
    }
  }

  private apiMessage(error: unknown, fallback: string): string {
    return (error as HttpErrorResponse)?.error?.error || fallback;
  }
}
