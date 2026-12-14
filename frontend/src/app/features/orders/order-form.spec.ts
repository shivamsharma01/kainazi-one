import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ChannelService } from '../channels/channel.service';
import { ProductService } from '../products/product.service';
import { WarehouseService } from '../warehouses/warehouse.service';
import { OrderFormPage } from './order-form';
import { OrderService } from './order.service';

describe('OrderFormPage', () => {
  const create = vi.fn();

  beforeEach(() => {
    create.mockReset();
  });

  async function render() {
    await TestBed.configureTestingModule({
      imports: [OrderFormPage],
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: {
            user: () => ({ role: 'MEMBER' }),
            loadMe: async () => ({ role: 'MEMBER' }),
            logout: async () => undefined,
          },
        },
        { provide: OrderService, useValue: { create } },
        {
          provide: ChannelService,
          useValue: {
            list: async () => ({
              items: [{ id: 'c1', displayName: 'Myntra' }],
              page: 0,
              size: 100,
              totalItems: 1,
              totalPages: 1,
            }),
          },
        },
        {
          provide: ProductService,
          useValue: {
            searchSkus: async () => ({
              items: [
                {
                  id: 's1',
                  productId: 'p1',
                  tenantId: 't1',
                  sellerSkuCode: 'TEE-M',
                  barcode: null,
                  variantAttributes: null,
                  status: 'ACTIVE',
                  createdAt: '',
                  updatedAt: '',
                },
              ],
              page: 0,
              size: 100,
              totalItems: 1,
              totalPages: 1,
            }),
          },
        },
        {
          provide: WarehouseService,
          useValue: {
            list: async () => ({
              items: [
                {
                  id: 'w1',
                  tenantId: 't1',
                  name: 'Delhi',
                  code: 'DEL',
                  description: null,
                  addressLine1: 'a',
                  addressLine2: null,
                  city: 'Delhi',
                  state: 'Delhi',
                  postalCode: '110001',
                  country: 'India',
                  contactPerson: null,
                  contactPhone: null,
                  status: 'ACTIVE',
                  mappingCount: 0,
                  createdAt: '',
                  updatedAt: '',
                },
              ],
              page: 0,
              size: 100,
              totalItems: 1,
              totalPages: 1,
            }),
          },
        },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(OrderFormPage);
    fixture.detectChanges();
    await fixture.componentInstance.ngOnInit();
    fixture.detectChanges();
    return fixture;
  }

  it('validates before create', async () => {
    const fixture = await render();
    await fixture.componentInstance.submit();
    expect(fixture.componentInstance.error()).toBe('Fix the highlighted fields before creating the order');
    expect(fixture.componentInstance.fieldError('channelConnectionId')).toBe('Choose a channel connection');
    expect(create).not.toHaveBeenCalled();
  });

  it('creates an order and navigates to details', async () => {
    create.mockResolvedValue({ id: 'o1' });
    const fixture = await render();
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    fixture.componentInstance.channelConnectionId = 'c1';
    fixture.componentInstance.customerName = 'Buyer';
    fixture.componentInstance.shippingLine1 = '1 Road';
    fixture.componentInstance.shippingCity = 'Delhi';
    fixture.componentInstance.shippingState = 'Delhi';
    fixture.componentInstance.shippingPostalCode = '110001';
    fixture.componentInstance.shippingCountry = 'India';
    fixture.componentInstance.items = [
      { skuId: 's1', warehouseId: 'w1', quantity: '2', unitPrice: '10', discount: '0', tax: '0' },
    ];
    await fixture.componentInstance.submit();
    expect(create).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith(['/orders', 'o1']);
  });

  it('surfaces API errors', async () => {
    create.mockRejectedValue(new HttpErrorResponse({ error: { error: 'Channel connection not found' }, status: 404 }));
    const fixture = await render();
    fixture.componentInstance.channelConnectionId = 'c1';
    fixture.componentInstance.customerName = 'Buyer';
    fixture.componentInstance.shippingLine1 = '1 Road';
    fixture.componentInstance.shippingCity = 'Delhi';
    fixture.componentInstance.shippingState = 'Delhi';
    fixture.componentInstance.shippingPostalCode = '110001';
    fixture.componentInstance.shippingCountry = 'India';
    fixture.componentInstance.items = [
      { skuId: 's1', warehouseId: 'w1', quantity: '1', unitPrice: '10', discount: '0', tax: '0' },
    ];
    await fixture.componentInstance.submit();
    expect(fixture.componentInstance.error()).toBe('Channel connection not found');
  });
});
