import { Component, OnInit, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ShipmentPage } from './shipping.models';
import { ShippingService } from './shipping.service';

@Component({
  selector: 'app-shipment-list',
  imports: [RouterLink],
  templateUrl: './shipment-list.html',
  styleUrl: './shipping.scss',
})
export class ShipmentListPage implements OnInit {
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly page = signal<ShipmentPage | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly shipping: ShippingService,
    private readonly router: Router,
  ) {}

  ngOnInit(): void {
    void this.load();
  }

  get isOwner(): boolean {
    return this.auth.user()?.role === 'OWNER';
  }

  async load(page = 0): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      this.page.set(await this.shipping.listShipments(page, 20));
    } catch {
      this.error.set('Could not load shipments');
    } finally {
      this.loading.set(false);
    }
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }
}
