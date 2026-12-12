import { Component, Input } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'app-empty-state',
  standalone: true,
  imports: [RouterLink],
  template: `
    <div class="empty-state card">
      <h3>{{ title }}</h3>
      @if (description) {
        <p class="muted">{{ description }}</p>
      }
      @if (actionLabel && actionLink) {
        <a class="btn" [routerLink]="actionLink">{{ actionLabel }}</a>
      }
      <ng-content />
    </div>
  `,
  styles: [
    `
      .empty-state {
        text-align: center;
        padding: var(--space-8) var(--space-5);
      }
      .empty-state h3 {
        margin-bottom: var(--space-2);
      }
      .empty-state .muted {
        margin: 0 auto var(--space-4);
        max-width: 36rem;
      }
    `,
  ],
})
export class EmptyState {
  @Input() title = 'Nothing here yet';
  @Input() description = '';
  @Input() actionLabel = '';
  @Input() actionLink: string | any[] | null = null;
}
