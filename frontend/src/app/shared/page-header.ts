import { Component, Input } from '@angular/core';

@Component({
  selector: 'app-page-header',
  standalone: true,
  template: `
    <div class="page-header toolbar">
      <div class="copy">
        <h1>{{ title }}</h1>
        @if (description) {
          <p class="muted">{{ description }}</p>
        }
      </div>
      <div class="actions">
        <ng-content select="[actions]" />
        <ng-content />
      </div>
    </div>
  `,
  styles: [
    `
      .page-header {
        margin-bottom: var(--space-5);
      }
      .page-header .copy p {
        margin: 0;
        max-width: 42rem;
      }
    `,
  ],
})
export class PageHeader {
  @Input({ required: true }) title!: string;
  @Input() description = '';
}
