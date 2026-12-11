import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { CourierConfigStatus, CourierEnvironment, CourierProviderCode } from './shipping.models';
import { ShippingService } from './shipping.service';

@Component({
  selector: 'app-courier-config-form',
  imports: [FormsModule, RouterLink],
  templateUrl: './courier-config-form.html',
  styleUrl: './shipping.scss',
})
export class CourierConfigFormPage implements OnInit {
  providerCode: CourierProviderCode = 'MOCK';
  displayName = '';
  environment: CourierEnvironment = 'TEST';
  status: CourierConfigStatus = 'ACTIVE';
  credentialsJson = '';
  readonly error = signal<string | null>(null);
  readonly busy = signal(false);
  readonly loading = signal(false);
  readonly editingId = signal<string | null>(null);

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
    if (this.auth.user()?.role !== 'OWNER') {
      await this.router.navigateByUrl('/shipping');
      return;
    }
    const id = this.route.snapshot.paramMap.get('id');
    if (!id) {
      return;
    }
    this.editingId.set(id);
    this.loading.set(true);
    try {
      const config = await this.shipping.getCourierConfig(id);
      this.providerCode = config.providerCode;
      this.displayName = config.displayName;
      this.environment = config.environment;
      this.status = config.status;
    } catch {
      this.error.set('Could not load courier configuration');
    } finally {
      this.loading.set(false);
    }
  }

  async submit(): Promise<void> {
    if (!this.displayName.trim()) {
      this.error.set('Display name is required');
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    const credentialsJson = this.credentialsJson.trim() || undefined;
    try {
      if (this.editingId()) {
        await this.shipping.updateCourierConfig(this.editingId()!, {
          displayName: this.displayName.trim(),
          status: this.status,
          environment: this.environment,
          credentialsJson,
        });
      } else {
        await this.shipping.createCourierConfig({
          providerCode: this.providerCode,
          displayName: this.displayName.trim(),
          environment: this.environment,
          credentialsJson,
        });
      }
      await this.router.navigateByUrl('/shipping/couriers');
    } catch (error) {
      const apiError = error as HttpErrorResponse;
      this.error.set(apiError.error?.error || 'Could not save courier configuration');
    } finally {
      this.busy.set(false);
    }
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }
}
