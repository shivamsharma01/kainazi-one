import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { parseApiError } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import { Alert, LoadingBlock, PageHeader } from '../../shared';
import { ChannelConnection } from '../channels/channel.models';
import { ChannelService } from '../channels/channel.service';
import { Sku } from '../products/product.models';
import { ProductService } from '../products/product.service';
import { Warehouse } from '../warehouses/warehouse.models';
import { WarehouseService } from '../warehouses/warehouse.service';
import {
  createOrderFormErrors,
  firstInvalidField,
  OrderFormFieldErrors,
  previewLineTotal,
} from './order-validation';
import { CreateOrderItemForm } from './order.models';
import { OrderService } from './order.service';

@Component({
  selector: 'app-order-form',
  imports: [FormsModule, RouterLink, PageHeader, Alert, LoadingBlock],
  templateUrl: './order-form.html',
  styleUrl: './orders.scss',
})
export class OrderFormPage implements OnInit {
  channelConnectionId = '';
  customerName = '';
  customerEmail = '';
  customerPhone = '';
  shippingLine1 = '';
  shippingLine2 = '';
  shippingCity = '';
  shippingState = '';
  shippingPostalCode = '';
  shippingCountry = 'India';
  currency = 'INR';
  discountAmount = '0';
  taxAmount = '0';
  shippingAmount = '0';
  notes = '';
  items: CreateOrderItemForm[] = [
    { skuId: '', warehouseId: '', quantity: '1', unitPrice: '0', discount: '0', tax: '0' },
  ];
  readonly channels = signal<ChannelConnection[]>([]);
  readonly skus = signal<Sku[]>([]);
  readonly warehouses = signal<Warehouse[]>([]);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly fieldErrors = signal<OrderFormFieldErrors>({});

  constructor(
    readonly auth: AuthService,
    private readonly orders: OrderService,
    private readonly channelService: ChannelService,
    private readonly products: ProductService,
    private readonly warehouseService: WarehouseService,
    private readonly router: Router,
  ) {}

  async ngOnInit(): Promise<void> {
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      const [channelPage, skuPage, warehousePage] = await Promise.all([
        this.channelService.list(0, 100),
        this.products.searchSkus('', 0, 100),
        this.warehouseService.list('', 'ACTIVE', 0, 100),
      ]);
      this.channels.set(channelPage.items);
      this.skus.set(skuPage.items.filter((sku) => sku.status === 'ACTIVE'));
      this.warehouses.set(warehousePage.items);
    } catch {
      this.error.set('Could not load form options');
    } finally {
      this.loading.set(false);
    }
  }

  addItem(): void {
    this.items = [
      ...this.items,
      { skuId: '', warehouseId: '', quantity: '1', unitPrice: '0', discount: '0', tax: '0' },
    ];
  }

  removeItem(index: number): void {
    this.items = this.items.filter((_, i) => i !== index);
  }

  previewTotal(): number {
    const itemsTotal = this.items.reduce((sum, item) => sum + previewLineTotal(item), 0);
    return (
      Math.round(
        (itemsTotal - (Number(this.discountAmount) || 0) + (Number(this.taxAmount) || 0) + (Number(this.shippingAmount) || 0)) *
          100,
      ) / 100
    );
  }

  fieldError(name: string): string | null {
    return this.fieldErrors()[name] ?? null;
  }

  async submit(): Promise<void> {
    const errors = createOrderFormErrors({
      channelConnectionId: this.channelConnectionId,
      customerName: this.customerName,
      shippingLine1: this.shippingLine1,
      shippingCity: this.shippingCity,
      shippingState: this.shippingState,
      shippingPostalCode: this.shippingPostalCode,
      shippingCountry: this.shippingCountry,
      items: this.items,
    });
    this.fieldErrors.set(errors);
    if (Object.keys(errors).length) {
      this.error.set('Fix the highlighted fields before creating the order');
      this.focusField(firstInvalidField(errors));
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      const created = await this.orders.create({
        channelConnectionId: this.channelConnectionId,
        customerName: this.customerName.trim(),
        customerEmail: this.customerEmail.trim() || undefined,
        customerPhone: this.customerPhone.trim() || undefined,
        shippingAddress: {
          line1: this.shippingLine1.trim(),
          line2: this.shippingLine2.trim() || undefined,
          city: this.shippingCity.trim(),
          state: this.shippingState.trim(),
          postalCode: this.shippingPostalCode.trim(),
          country: this.shippingCountry.trim(),
        },
        currency: this.currency.trim() || 'INR',
        discountAmount: Number(this.discountAmount) || 0,
        taxAmount: Number(this.taxAmount) || 0,
        shippingAmount: Number(this.shippingAmount) || 0,
        notes: this.notes.trim() || undefined,
        items: this.items.map((item) => ({
          skuId: item.skuId,
          warehouseId: item.warehouseId,
          quantity: Number(item.quantity),
          unitPrice: Number(item.unitPrice),
          discount: Number(item.discount) || 0,
          tax: Number(item.tax) || 0,
        })),
      });
      await this.router.navigate(['/orders', created.id]);
    } catch (error) {
      const parsed = parseApiError(error, 'Could not create the order');
      this.error.set(parsed.message);
      if (parsed.fieldErrors.length) {
        const mapped: OrderFormFieldErrors = {};
        for (const field of parsed.fieldErrors) {
          mapped[field.field] = field.message;
        }
        this.fieldErrors.set(mapped);
        this.focusField(firstInvalidField(mapped));
      }
    } finally {
      this.busy.set(false);
    }
  }

  private focusField(name: string | null): void {
    if (!name || typeof document === 'undefined') {
      return;
    }
    const itemMatch = /^items\.(\d+)\.(.+)$/.exec(name);
    const candidates = itemMatch ? [`${itemMatch[2]}${itemMatch[1]}`, name] : [name];
    for (const candidate of candidates) {
      const el = document.querySelector<HTMLElement>(`[name="${candidate}"]`);
      if (el) {
        el.focus();
        return;
      }
    }
  }
}
