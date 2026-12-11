import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { productFormError, skuFormError } from './product-validation';
import { Product, Sku } from './product.models';
import { ProductService } from './product.service';

@Component({
  selector: 'app-product-detail',
  imports: [FormsModule, RouterLink],
  templateUrl: './product-detail.html',
  styleUrl: './products.scss',
})
export class ProductDetailPage implements OnInit {
  name = '';
  description = '';
  brand = '';
  sellerSkuCode = '';
  barcode = '';
  variantAttributes = '';
  editingSkuId: string | null = null;
  editSellerSkuCode = '';
  editBarcode = '';
  editVariantAttributes = '';

  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);
  readonly product = signal<Product | null>(null);
  readonly skus = signal<Sku[]>([]);
  readonly busy = signal(false);

  constructor(
    readonly auth: AuthService,
    private readonly products: ProductService,
    private readonly route: ActivatedRoute,
    private readonly router: Router,
  ) {}

  async ngOnInit(): Promise<void> {
    const navigationMessage = history.state?.message;
    if (typeof navigationMessage === 'string') {
      this.message.set(navigationMessage);
    }
    await this.reload();
  }

  async reload(): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      const id = this.route.snapshot.paramMap.get('id');
      if (!id) {
        this.error.set('Product not found');
        return;
      }
      const product = await this.products.get(id);
      this.product.set(product);
      this.name = product.name;
      this.description = product.description ?? '';
      this.brand = product.brand ?? '';
      this.skus.set(await this.products.listSkus(id));
    } catch {
      this.error.set('Could not load that product');
    } finally {
      this.loading.set(false);
    }
  }

  async saveProduct(): Promise<void> {
    const current = this.product();
    if (!current) {
      return;
    }
    const validation = productFormError({ name: this.name, description: this.description, brand: this.brand });
    if (validation) {
      this.error.set(validation);
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      this.product.set(
        await this.products.update(current.id, {
          name: this.name.trim(),
          description: this.description.trim() || undefined,
          brand: this.brand.trim() || undefined,
        }),
      );
      this.message.set('Product updated');
    } catch (error) {
      this.error.set(this.apiMessage(error, 'Could not update the product'));
    } finally {
      this.busy.set(false);
    }
  }

  async archiveProduct(): Promise<void> {
    const current = this.product();
    if (!current || !confirm('Archive this product?')) {
      return;
    }
    this.error.set(null);
    try {
      this.product.set(await this.products.archive(current.id));
      this.message.set('Product archived');
    } catch (error) {
      this.error.set(this.apiMessage(error, 'Could not archive the product'));
    }
  }

  async addSku(): Promise<void> {
    const current = this.product();
    if (!current) {
      return;
    }
    const validation = skuFormError({
      sellerSkuCode: this.sellerSkuCode,
      barcode: this.barcode,
      variantAttributes: this.variantAttributes,
    });
    if (validation) {
      this.error.set(validation);
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.products.createSku(current.id, {
        sellerSkuCode: this.sellerSkuCode.trim(),
        barcode: this.barcode.trim() || undefined,
        variantAttributes: this.variantAttributes.trim() || undefined,
      });
      this.sellerSkuCode = '';
      this.barcode = '';
      this.variantAttributes = '';
      this.skus.set(await this.products.listSkus(current.id));
      this.message.set('SKU added');
    } catch (error) {
      this.error.set(this.apiMessage(error, 'Could not add the SKU'));
    } finally {
      this.busy.set(false);
    }
  }

  startEdit(sku: Sku): void {
    this.editingSkuId = sku.id;
    this.editSellerSkuCode = sku.sellerSkuCode;
    this.editBarcode = sku.barcode ?? '';
    this.editVariantAttributes = sku.variantAttributes ?? '';
  }

  async saveSku(): Promise<void> {
    if (!this.editingSkuId) {
      return;
    }
    const validation = skuFormError({
      sellerSkuCode: this.editSellerSkuCode,
      barcode: this.editBarcode,
      variantAttributes: this.editVariantAttributes,
    });
    if (validation) {
      this.error.set(validation);
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.products.updateSku(this.editingSkuId, {
        sellerSkuCode: this.editSellerSkuCode.trim(),
        barcode: this.editBarcode.trim() || undefined,
        variantAttributes: this.editVariantAttributes.trim() || undefined,
      });
      const current = this.product();
      if (current) {
        this.skus.set(await this.products.listSkus(current.id));
      }
      this.editingSkuId = null;
      this.message.set('SKU updated');
    } catch (error) {
      this.error.set(this.apiMessage(error, 'Could not update the SKU'));
    } finally {
      this.busy.set(false);
    }
  }

  async archiveSku(sku: Sku): Promise<void> {
    if (!confirm('Archive this SKU?')) {
      return;
    }
    this.error.set(null);
    try {
      await this.products.archiveSku(sku.id);
      const current = this.product();
      if (current) {
        this.skus.set(await this.products.listSkus(current.id));
      }
      this.message.set('SKU archived');
    } catch (error) {
      this.error.set(this.apiMessage(error, 'Could not archive the SKU'));
    }
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }

  private apiMessage(error: unknown, fallback: string): string {
    const apiError = error as HttpErrorResponse;
    return apiError.error?.error || fallback;
  }
}
