import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { productFormError } from './product-validation';
import { ProductService } from './product.service';

@Component({
  selector: 'app-product-form',
  imports: [FormsModule, RouterLink],
  templateUrl: './product-form.html',
  styleUrl: './products.scss',
})
export class ProductFormPage implements OnInit {
  name = '';
  description = '';
  brand = '';
  readonly error = signal<string | null>(null);
  readonly busy = signal(false);

  constructor(
    readonly auth: AuthService,
    private readonly products: ProductService,
    private readonly router: Router,
  ) {}

  async ngOnInit(): Promise<void> {
    if (!this.auth.user()) {
      await this.auth.loadMe();
    }
  }

  async submit(): Promise<void> {
    const validation = productFormError({
      name: this.name,
      description: this.description,
      brand: this.brand,
    });
    if (validation) {
      this.error.set(validation);
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      const saved = await this.products.create({
        name: this.name.trim(),
        description: this.description.trim() || undefined,
        brand: this.brand.trim() || undefined,
      });
      await this.router.navigate(['/products', saved.id], { state: { message: 'Product created' } });
    } catch (error) {
      const apiError = error as HttpErrorResponse;
      this.error.set(apiError.error?.error || 'Could not save the product');
    } finally {
      this.busy.set(false);
    }
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }
}
