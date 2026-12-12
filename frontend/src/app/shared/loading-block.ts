import { Component, Input } from '@angular/core';

@Component({
  selector: 'app-loading-block',
  standalone: true,
  template: `
    <div class="loading-block card" role="status" aria-live="polite">
      <span class="dot" aria-hidden="true"></span>
      <span>{{ message }}</span>
    </div>
  `,
  styles: [
    `
      .loading-block {
        display: flex;
        align-items: center;
        gap: var(--space-3);
        color: var(--muted);
        font-size: var(--text-sm);
      }
      .dot {
        width: 0.65rem;
        height: 0.65rem;
        border-radius: 50%;
        background: var(--accent);
        animation: pulse 1s ease-in-out infinite;
      }
      @keyframes pulse {
        0%,
        100% {
          opacity: 0.35;
          transform: scale(0.85);
        }
        50% {
          opacity: 1;
          transform: scale(1);
        }
      }
    `,
  ],
})
export class LoadingBlock {
  @Input() message = 'Loading…';
}
