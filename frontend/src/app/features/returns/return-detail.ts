import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import {
  InspectItemPayload,
  ReceiveItemPayload,
  RETURN_DISPOSITIONS,
  ReturnDetail,
  ReturnDisposition,
  ReturnItem,
  ReturnStatus,
  ReturnStatusHistoryEntry,
} from './returns.models';
import { ReturnsService } from './returns.service';

export interface InspectRow {
  // number inputs bound with ngModel yield numbers (or null when cleared)
  accepted: string | number | null;
  rejected: string | number | null;
  disposition: ReturnDisposition;
  restock: string | number | null;
  notes: string;
  warehouseId: string;
}

export interface RestockPreview {
  restockQuantity: number;
  notRestockedQuantity: number;
  warehouseId: string;
  summary: string;
}

export function defaultInspectRow(item: ReturnItem): InspectRow {
  const disposition = item.disposition ?? 'RESTOCK';
  const accepted = item.disposition ? item.acceptedQuantity : item.receivedQuantity;
  const rejected = item.disposition ? item.rejectedQuantity : 0;
  return {
    accepted: String(accepted),
    rejected: String(rejected),
    disposition,
    restock: String(disposition === 'RESTOCK' ? accepted : 0),
    notes: item.inspectionNotes ?? '',
    warehouseId: item.receivingWarehouseId ?? item.warehouseId,
  };
}

function toInt(value: string | number | null | undefined): number {
  const text = (value ?? '').toString().trim();
  if (text === '') {
    return Number.NaN;
  }
  return Number(text);
}

/** Shows what an inspection line will do to inventory before it is submitted. */
export function restockPreview(item: ReturnItem, row: InspectRow): RestockPreview {
  const accepted = Math.max(0, toInt(row.accepted) || 0);
  const restock = row.disposition === 'RESTOCK' ? Math.max(0, toInt(row.restock) || 0) : 0;
  const warehouseId = row.warehouseId.trim() || item.receivingWarehouseId || item.warehouseId;
  const notRestocked = Math.max(0, accepted - restock);
  const summary =
    restock > 0
      ? `Restock ${restock} unit(s) to warehouse ${warehouseId}; ${notRestocked} accepted unit(s) will not be added to stock.`
      : `No stock will be added (${row.disposition}).`;
  return { restockQuantity: restock, notRestockedQuantity: notRestocked, warehouseId, summary };
}

/** Validates inspection input for items that still need inspecting. */
export function validateInspection(
  items: ReturnItem[],
  rows: Record<string, InspectRow>,
): { error: string | null; payload: InspectItemPayload[] } {
  const payload: InspectItemPayload[] = [];
  for (const item of items) {
    if (item.restockedQuantity > 0) {
      continue;
    }
    const row = rows[item.id];
    if (!row) {
      continue;
    }
    const accepted = toInt(row.accepted);
    const rejected = toInt(row.rejected);
    const restock = toInt(row.restock);
    const label = item.id;
    if (![accepted, rejected, restock].every((n) => Number.isInteger(n) && n >= 0)) {
      return { error: `Item ${label}: quantities must be whole numbers of 0 or more`, payload: [] };
    }
    if (accepted + rejected > item.receivedQuantity) {
      return {
        error: `Item ${label}: accepted plus rejected cannot exceed received quantity (${item.receivedQuantity})`,
        payload: [],
      };
    }
    if (row.disposition === 'RESTOCK') {
      if (restock > accepted) {
        return { error: `Item ${label}: restock quantity cannot exceed accepted quantity`, payload: [] };
      }
    } else if (restock !== 0) {
      return { error: `Item ${label}: only the RESTOCK disposition can restock inventory`, payload: [] };
    }
    payload.push({
      returnItemId: item.id,
      acceptedQuantity: accepted,
      rejectedQuantity: rejected,
      disposition: row.disposition,
      restockQuantity: restock,
      inspectionNotes: row.notes.trim() || undefined,
      receivingWarehouseId: row.warehouseId.trim() || undefined,
    });
  }
  if (!payload.length) {
    return { error: 'There are no items left to inspect', payload: [] };
  }
  return { error: null, payload };
}

@Component({
  selector: 'app-return-detail',
  imports: [FormsModule, RouterLink],
  templateUrl: './return-detail.html',
  styleUrl: './returns.scss',
})
export class ReturnDetailPage implements OnInit {
  readonly dispositions = RETURN_DISPOSITIONS;
  actionReason = '';
  receiveWarehouseId = '';
  receiveQuantities: Record<string, string | number | null> = {};
  inspectRows: Record<string, InspectRow> = {};
  readonly detail = signal<ReturnDetail | null>(null);
  readonly history = signal<ReturnStatusHistoryEntry[]>([]);
  readonly loading = signal(true);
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
    if (!this.auth.user()) {
      await this.auth.loadMe();
    }
    await this.reload();
  }

  async reload(): Promise<void> {
    const id = this.route.snapshot.paramMap.get('id');
    if (!id) {
      this.error.set('Return not found');
      this.loading.set(false);
      return;
    }
    this.loading.set(true);
    try {
      const detail = await this.returns.get(id);
      this.detail.set(detail);
      this.history.set(await this.returns.history(id));
      for (const item of detail.items) {
        this.receiveQuantities[item.id] = String(item.receivedQuantity || item.requestedQuantity);
        this.inspectRows[item.id] = defaultInspectRow(item);
        if (!this.receiveWarehouseId) {
          this.receiveWarehouseId = item.receivingWarehouseId ?? item.warehouseId ?? '';
        }
      }
    } catch {
      this.error.set('Could not load return');
      this.detail.set(null);
    } finally {
      this.loading.set(false);
    }
  }

  statusClass(status: ReturnStatus): string {
    return `status status-${status.toLowerCase()}`;
  }

  canApprove(status: ReturnStatus): boolean {
    return status === 'REQUESTED';
  }

  canReject(status: ReturnStatus): boolean {
    return status === 'REQUESTED';
  }

  canMarkInTransit(status: ReturnStatus): boolean {
    return status === 'APPROVED';
  }

  canCancel(status: ReturnStatus): boolean {
    return status === 'REQUESTED' || status === 'APPROVED' || status === 'IN_TRANSIT';
  }

  canReceive(status: ReturnStatus): boolean {
    return status === 'IN_TRANSIT';
  }

  canInspect(status: ReturnStatus): boolean {
    return status === 'RECEIVED' || status === 'INSPECTING';
  }

  canComplete(status: ReturnStatus): boolean {
    return status === 'INSPECTING';
  }

  hasActions(status: ReturnStatus): boolean {
    return this.canCancel(status) || this.canInspect(status);
  }

  preview(item: ReturnItem): RestockPreview | null {
    const row = this.inspectRows[item.id];
    return row ? restockPreview(item, row) : null;
  }

  totalRestockPreview(): number {
    const detail = this.detail();
    if (!detail) {
      return 0;
    }
    return detail.items
      .filter((item) => item.restockedQuantity === 0)
      .reduce((sum, item) => sum + (this.preview(item)?.restockQuantity ?? 0), 0);
  }

  onDispositionChange(item: ReturnItem): void {
    const row = this.inspectRows[item.id];
    if (!row) {
      return;
    }
    this.inspectRows[item.id] = {
      ...row,
      restock: row.disposition === 'RESTOCK' ? row.accepted : '0',
    };
  }

  async approve(): Promise<void> {
    await this.run('Return approved', (id) => this.returns.approve(id, this.actionReason.trim() || undefined));
  }

  async markInTransit(): Promise<void> {
    await this.run('Return marked in transit', (id) =>
      this.returns.markInTransit(id, this.actionReason.trim() || undefined),
    );
  }

  async reject(): Promise<void> {
    if (!this.requireReason('rejecting')) {
      return;
    }
    if (!confirm('Reject this return request?')) {
      return;
    }
    await this.run('Return rejected', (id) => this.returns.reject(id, this.actionReason.trim()));
  }

  async cancel(): Promise<void> {
    if (!this.requireReason('cancelling')) {
      return;
    }
    if (!confirm('Cancel this return?')) {
      return;
    }
    await this.run('Return cancelled', (id) => this.returns.cancel(id, this.actionReason.trim()));
  }

  async receive(): Promise<void> {
    const detail = this.detail();
    if (!detail) {
      return;
    }
    this.error.set(null);
    if (!this.receiveWarehouseId.trim()) {
      this.error.set('Receiving warehouse id is required');
      return;
    }
    const items: ReceiveItemPayload[] = [];
    for (const item of detail.items) {
      const quantity = toInt(this.receiveQuantities[item.id]);
      if (!Number.isInteger(quantity) || quantity < 0 || quantity > item.requestedQuantity) {
        this.error.set(`Received quantity for ${item.id} must be between 0 and ${item.requestedQuantity}`);
        return;
      }
      items.push({ returnItemId: item.id, receivedQuantity: quantity });
    }
    await this.run('Return received', (id) =>
      this.returns.receive(id, { receivingWarehouseId: this.receiveWarehouseId.trim(), items }),
    );
  }

  async inspect(): Promise<void> {
    const detail = this.detail();
    if (!detail) {
      return;
    }
    this.error.set(null);
    const checked = validateInspection(detail.items, this.inspectRows);
    if (checked.error) {
      this.error.set(checked.error);
      return;
    }
    await this.run('Inspection saved', (id) => this.returns.inspect(id, { items: checked.payload }));
  }

  async complete(): Promise<void> {
    if (!confirm('Complete this return? No further changes are possible.')) {
      return;
    }
    await this.run('Return completed', (id) => this.returns.complete(id, this.actionReason.trim() || undefined));
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }

  private requireReason(verb: string): boolean {
    if (!this.actionReason.trim()) {
      this.error.set(`A reason is required when ${verb} a return`);
      return false;
    }
    return true;
  }

  private async run(success: string, work: (id: string) => Promise<ReturnDetail>): Promise<void> {
    const id = this.detail()?.id;
    if (!id) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.message.set(null);
    try {
      await work(id);
      this.actionReason = '';
      await this.reload();
      this.message.set(success);
    } catch (error) {
      const apiError = error as HttpErrorResponse;
      this.error.set(apiError.error?.error || 'Return action failed');
    } finally {
      this.busy.set(false);
    }
  }
}
