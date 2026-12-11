import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { warehouseFormError } from './warehouse-validation';
import { WarehouseService } from './warehouse.service';

@Component({
  selector: 'app-warehouse-form',
  imports: [FormsModule, RouterLink],
  templateUrl: './warehouse-form.html',
  styleUrl: './warehouses.scss',
})
export class WarehouseFormPage implements OnInit {
  name = '';
  code = '';
  description = '';
  addressLine1 = '';
  addressLine2 = '';
  city = '';
  state = '';
  postalCode = '';
  country = 'India';
  contactPerson = '';
  contactPhone = '';
  readonly error = signal<string | null>(null);
  readonly busy = signal(false);
  readonly loading = signal(false);
  readonly editingId = signal<string | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly warehouses: WarehouseService,
    private readonly route: ActivatedRoute,
    private readonly router: Router,
  ) {}

  async ngOnInit(): Promise<void> {
    if (!this.auth.user()) {
      await this.auth.loadMe();
    }
    const id = this.route.snapshot.paramMap.get('id');
    if (!id) {
      return;
    }
    this.editingId.set(id);
    this.loading.set(true);
    try {
      const warehouse = await this.warehouses.get(id);
      this.name = warehouse.name;
      this.code = warehouse.code;
      this.description = warehouse.description ?? '';
      this.addressLine1 = warehouse.addressLine1;
      this.addressLine2 = warehouse.addressLine2 ?? '';
      this.city = warehouse.city;
      this.state = warehouse.state;
      this.postalCode = warehouse.postalCode;
      this.country = warehouse.country;
      this.contactPerson = warehouse.contactPerson ?? '';
      this.contactPhone = warehouse.contactPhone ?? '';
    } catch {
      this.error.set('Could not load that warehouse');
    } finally {
      this.loading.set(false);
    }
  }

  async submit(): Promise<void> {
    const validation = warehouseFormError(this.formValue());
    if (validation) {
      this.error.set(validation);
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    const payload = this.payload();
    try {
      const saved = this.editingId()
        ? await this.warehouses.update(this.editingId()!, payload)
        : await this.warehouses.create(payload);
      await this.router.navigate(['/warehouses', saved.id], {
        state: { message: this.editingId() ? 'Warehouse updated' : 'Warehouse created' },
      });
    } catch (error) {
      const apiError = error as HttpErrorResponse;
      this.error.set(apiError.error?.error || 'Could not save the warehouse');
    } finally {
      this.busy.set(false);
    }
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }

  private formValue() {
    return {
      name: this.name,
      code: this.code,
      description: this.description,
      addressLine1: this.addressLine1,
      addressLine2: this.addressLine2,
      city: this.city,
      state: this.state,
      postalCode: this.postalCode,
      country: this.country,
      contactPerson: this.contactPerson,
      contactPhone: this.contactPhone,
    };
  }

  private payload(): Record<string, string | undefined> {
    return {
      name: this.name.trim(),
      code: this.code.trim(),
      description: this.description.trim() || undefined,
      addressLine1: this.addressLine1.trim(),
      addressLine2: this.addressLine2.trim() || undefined,
      city: this.city.trim(),
      state: this.state.trim(),
      postalCode: this.postalCode.trim(),
      country: this.country.trim(),
      contactPerson: this.contactPerson.trim() || undefined,
      contactPhone: this.contactPhone.trim() || undefined,
    };
  }
}
