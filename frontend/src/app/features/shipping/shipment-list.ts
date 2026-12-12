import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { parseApiError } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import { ShipmentPage } from './shipping.models';
import { ShippingService } from './shipping.service';
import { Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge } from '../../shared';

@Component({
  selector: 'app-shipment-list',
  imports: [FormsModule, RouterLink, Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge],
  templateUrl: './shipment-list.html',
  styleUrl: './shipping.scss',
})
export class ShipmentListPage implements OnInit {
  q = '';
  bookingStatus = '';
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly page = signal<ShipmentPage | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly shipping: ShippingService,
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
      this.page.set(
        await this.shipping.listShipments(page, 20, {
          q: this.q.trim() || undefined,
          bookingStatus: this.bookingStatus || undefined,
        }),
      );
    } catch (error) {
      this.error.set(parseApiError(error, 'Could not load shipments').message);
      this.page.set(null);
    } finally {
      this.loading.set(false);
    }
  }

  async search(): Promise<void> {
    await this.load(0);
  }
}
