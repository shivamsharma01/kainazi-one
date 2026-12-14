import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { parseApiError } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import { Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge } from '../../shared';
import { ProductPage, SkuPage } from './product.models';
import { ProductService } from './product.service';

@Component({
  selector: 'app-product-list',
  imports: [FormsModule, RouterLink, Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge],
  templateUrl: './product-list.html',
  styleUrl: './products.scss',
})
export class ProductListPage implements OnInit {
  query = '';
  skuQuery = '';
  appliedQuery = '';
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly page = signal<ProductPage | null>(null);
  readonly skuResults = signal<SkuPage | null>(null);
  readonly skuError = signal<string | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly products: ProductService,
  ) {}

  ngOnInit(): void {
    void this.load();
  }

  hasAppliedFilter(): boolean {
    return this.appliedQuery.trim().length > 0;
  }

  async load(page = 0): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      this.page.set(await this.products.list(this.query, page, 20));
      this.appliedQuery = this.query.trim();
    } catch (error) {
      this.error.set(parseApiError(error, 'Could not load products').message);
      this.page.set(null);
    } finally {
      this.loading.set(false);
    }
  }

  async retry(): Promise<void> {
    await this.load(this.page()?.page ?? 0);
  }

  async search(): Promise<void> {
    await this.load(0);
  }

  async searchSkus(): Promise<void> {
    this.skuError.set(null);
    try {
      this.skuResults.set(await this.products.searchSkus(this.skuQuery, 0, 20));
    } catch (error) {
      this.skuError.set(parseApiError(error, 'Could not search SKUs').message);
      this.skuResults.set(null);
    }
  }
}
