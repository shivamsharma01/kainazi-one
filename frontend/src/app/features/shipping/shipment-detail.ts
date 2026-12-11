import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { CourierConfig, ShipmentShipping, TRACKING_STATUSES, TrackingStatus } from './shipping.models';
import { ShippingService } from './shipping.service';

@Component({
  selector: 'app-shipment-detail',
  imports: [FormsModule, RouterLink],
  templateUrl: './shipment-detail.html',
  styleUrl: './shipping.scss',
})
export class ShipmentDetailPage implements OnInit {
  readonly statuses = TRACKING_STATUSES;
  courierConfigId = '';
  manualTrackingNumber = '';
  manualCarrierName = '';
  trackStatus: TrackingStatus = 'IN_TRANSIT';
  trackDescription = '';
  trackLocation = '';
  readonly detail = signal<ShipmentShipping | null>(null);
  readonly configs = signal<CourierConfig[]>([]);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly shipping: ShippingService,
    private readonly route: ActivatedRoute,
    private readonly router: Router,
  ) {}

  async ngOnInit(): Promise<void> {
    if (!this.auth.user()) {
      await this.auth.loadMe();
    }
    await this.reload();
  }

  get bookableConfigs(): CourierConfig[] {
    return this.configs().filter((c) => c.status === 'ACTIVE' && c.providerCode !== 'MANUAL');
  }

  async reload(): Promise<void> {
    const id = this.route.snapshot.paramMap.get('id');
    if (!id) {
      this.error.set('Shipment not found');
      this.loading.set(false);
      return;
    }
    this.loading.set(true);
    this.error.set(null);
    try {
      const [detail, configs] = await Promise.all([
        this.shipping.getShipping(id),
        this.shipping.listCourierConfigs(),
      ]);
      this.detail.set(detail);
      this.configs.set(configs);
      if (!this.courierConfigId && this.bookableConfigs.length) {
        this.courierConfigId = this.bookableConfigs[0].id;
      }
    } catch {
      this.error.set('Could not load shipment shipping details');
      this.detail.set(null);
    } finally {
      this.loading.set(false);
    }
  }

  async book(): Promise<void> {
    const detail = this.detail();
    if (!detail || !this.courierConfigId) {
      this.error.set('Select a courier configuration');
      return;
    }
    await this.run('Shipment booked', () =>
      this.shipping.book(detail.id, this.courierConfigId, `ui-book-${detail.id}`),
    );
  }

  async bookManual(): Promise<void> {
    const detail = this.detail();
    if (!detail || !this.manualTrackingNumber.trim()) {
      this.error.set('Enter an AWB / tracking number');
      return;
    }
    await this.run('Manual booking saved', () =>
      this.shipping.bookManual(
        detail.id,
        this.manualTrackingNumber.trim(),
        this.manualCarrierName.trim() || undefined,
        `ui-manual-${detail.id}`,
      ),
    );
  }

  async cancelBooking(): Promise<void> {
    const detail = this.detail();
    if (!detail) {
      return;
    }
    await this.run('Booking cancelled', () => this.shipping.cancelBooking(detail.id));
  }

  async generateLabel(): Promise<void> {
    const detail = this.detail();
    if (!detail) {
      return;
    }
    await this.run('Label generated', async () => {
      await this.shipping.generateLabel(detail.id);
      return this.shipping.getShipping(detail.id);
    });
  }

  async downloadLabel(labelId: string, fileName: string): Promise<void> {
    try {
      const blob = await this.shipping.downloadLabel(labelId);
      const url = URL.createObjectURL(blob);
      const anchor = document.createElement('a');
      anchor.href = url;
      anchor.download = fileName || 'shipping-label.pdf';
      anchor.click();
      URL.revokeObjectURL(url);
    } catch {
      this.error.set('Could not download label');
    }
  }

  async syncTracking(): Promise<void> {
    const detail = this.detail();
    if (!detail) {
      return;
    }
    await this.run('Tracking synced', async () => {
      await this.shipping.syncTracking(detail.id);
      return this.shipping.getShipping(detail.id);
    });
  }

  async addTracking(): Promise<void> {
    const detail = this.detail();
    if (!detail) {
      return;
    }
    await this.run('Tracking event added', async () => {
      await this.shipping.addManualTracking(detail.id, {
        status: this.trackStatus,
        description: this.trackDescription.trim() || undefined,
        location: this.trackLocation.trim() || undefined,
      });
      return this.shipping.getShipping(detail.id);
    });
  }

  private async run(okMessage: string, action: () => Promise<ShipmentShipping>): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    this.message.set(null);
    try {
      this.detail.set(await action());
      this.message.set(okMessage);
    } catch (error) {
      const apiError = error as HttpErrorResponse;
      this.error.set(apiError.error?.error || 'Shipping action failed');
    } finally {
      this.busy.set(false);
    }
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }
}
