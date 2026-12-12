import { Component, Input } from '@angular/core';

export type AlertTone = 'info' | 'success' | 'warning' | 'danger';

@Component({
  selector: 'app-alert',
  standalone: true,
  template: `
    <div
      class="app-alert {{ tone }}"
      [attr.role]="role"
      [attr.aria-live]="role === 'alert' ? 'assertive' : 'polite'"
      aria-atomic="true"
    >
      <ng-content />
    </div>
  `,
  styles: [
    `
      .app-alert {
        padding: var(--space-3) var(--space-4);
        border-radius: var(--radius-md);
        border: 1px solid var(--border);
        background: var(--surface);
        font-size: var(--text-sm);
      }
      .app-alert.info {
        background: var(--info-subtle);
        border-color: color-mix(in srgb, var(--info) 30%, var(--border));
        color: var(--info);
      }
      .app-alert.success {
        background: var(--success-subtle);
        border-color: color-mix(in srgb, var(--success) 30%, var(--border));
        color: var(--success);
      }
      .app-alert.warning {
        background: var(--warning-subtle);
        border-color: color-mix(in srgb, var(--warning) 30%, var(--border));
        color: var(--warning);
      }
      .app-alert.danger {
        background: var(--danger-subtle);
        border-color: color-mix(in srgb, var(--danger) 30%, var(--border));
        color: var(--danger);
      }
    `,
  ],
})
export class Alert {
  @Input() tone: AlertTone = 'info';
  @Input() role: 'status' | 'alert' = 'status';
}
