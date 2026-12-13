import { Component, Input } from '@angular/core';

export type StatusTone = 'neutral' | 'info' | 'success' | 'warning' | 'danger';

const TONE_BY_STATUS: Record<string, StatusTone> = {
  NEW: 'info',
  ON_HOLD: 'warning',
  CONFIRMED: 'success',
  PROCESSING: 'success',
  PARTIALLY_FULFILLED: 'success',
  FULFILLED: 'success',
  CANCELLED: 'danger',
  ACTIVE: 'success',
  INACTIVE: 'danger',
  FAILED: 'danger',
  IGNORED: 'warning',
  FAILED_RETRYABLE: 'warning',
  RETRY_SCHEDULED: 'warning',
  OPEN: 'info',
  RESOLVED: 'success',
  REQUESTED: 'info',
  RECEIVED: 'info',
  INSPECTING: 'info',
  APPROVED: 'success',
  REJECTED: 'danger',
  COMPLETED: 'success',
  PENDING: 'warning',
  CREATED: 'info',
  PACKED: 'success',
  READY_TO_SHIP: 'success',
  SHIPPED: 'success',
  DELIVERED: 'success',
  IN_TRANSIT: 'warning',
  RTO: 'danger',
  MOCKIFY: 'info',
  PRODUCTION: 'success',
  CONFIGURED: 'info',
  ELIGIBLE: 'warning',
  WARNING: 'warning',
  ASSIGNED: 'info',
  GENERATED: 'info',
  RECONCILED: 'info',
  SOURCE_LOADED: 'info',
  TEMPLATE_READY: 'info',
  REUPLOAD_VALIDATED: 'info',
  OVERDUE: 'danger',
  DUE_SOON: 'warning',
  OK: 'success',
  NONE: 'neutral',
  UNKNOWN: 'warning',
  UNVERIFIED: 'warning',
};

@Component({
  selector: 'app-status-badge',
  standalone: true,
  template: `<span class="status-badge {{ toneClass }}">{{ label }}</span>`,
})
export class StatusBadge {
  @Input({ required: true }) value: string | null | undefined;
  @Input() tone: StatusTone | null = null;

  get label(): string {
    return (this.value || '—').replaceAll('_', ' ');
  }

  get toneClass(): StatusTone {
    const key = (this.value || '').toUpperCase();
    return this.tone || TONE_BY_STATUS[key] || 'neutral';
  }
}
