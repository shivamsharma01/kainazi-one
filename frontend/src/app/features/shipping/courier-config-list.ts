import { Component, OnInit, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { CourierConfig } from './shipping.models';
import { ShippingService } from './shipping.service';
import { Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge } from '../../shared';

@Component({
  selector: 'app-courier-config-list',
  imports: [RouterLink, Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge],
  templateUrl: './courier-config-list.html',
  styleUrl: './shipping.scss',
})
export class CourierConfigListPage implements OnInit {
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);
  readonly configs = signal<CourierConfig[]>([]);

  constructor(
    readonly auth: AuthService,
    private readonly shipping: ShippingService,
    private readonly router: Router,
  ) {}

  async ngOnInit(): Promise<void> {
    if (!this.auth.user()) {
      await this.auth.loadMe();
    }
    if (this.auth.user()?.role !== 'OWNER') {
      await this.router.navigateByUrl('/shipping');
      return;
    }
    await this.load();
  }

  async load(): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      this.configs.set(await this.shipping.listCourierConfigs());
    } catch {
      this.error.set('Could not load courier configurations');
    } finally {
      this.loading.set(false);
    }
  }

  async deactivate(config: CourierConfig): Promise<void> {
    this.message.set(null);
    this.error.set(null);
    try {
      await this.shipping.deactivateCourierConfig(config.id);
      this.message.set(`${config.displayName} deactivated`);
      await this.load();
    } catch {
      this.error.set('Could not deactivate configuration');
    }
  }
}
