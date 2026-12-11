import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ProductPage, SkuPage } from './product.models';
import { ProductService } from './product.service';

@Component({
  selector: 'app-product-list',
  imports: [FormsModule, RouterLink],
  templateUrl: './product-list.html',
  styleUrl: './products.scss',
})
export class ProductListPage implements OnInit {
  query = '';
  skuQuery = '';
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly page = signal<ProductPage | null>(null);
  readonly skuResults = signal<SkuPage | null>(null);
  readonly skuError = signal<string | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly products: ProductService,
    private readonly router: Router,
  ) {}

  ngOnInit(): void {
    void this.load();
  }

  async load(page = 0): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      this.page.set(await this.products.list(this.query, page, 20));
    } catch {
      this.error.set('Could not load products');
    } finally {
      this.loading.set(false);
    }
  }

  async search(): Promise<void> {
    await this.load(0);
  }

  async searchSkus(): Promise<void> {
    this.skuError.set(null);
    try {
      this.skuResults.set(await this.products.searchSkus(this.skuQuery, 0, 20));
    } catch {
      this.skuError.set('Could not search SKUs');
    }
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }
}
