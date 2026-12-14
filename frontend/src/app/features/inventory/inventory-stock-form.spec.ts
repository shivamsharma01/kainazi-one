import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter, Router } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ProductService } from '../products/product.service';
import { WarehouseService } from '../warehouses/warehouse.service';
import { InventoryStockFormPage } from './inventory-stock-form';
import { InventoryService } from './inventory.service';

describe('InventoryStockFormPage', () => {
  const receive = vi.fn();
  const issue = vi.fn();
  const adjust = vi.fn();
  const confirmSpy = vi.spyOn(window, 'confirm');

  beforeEach(() => {
    receive.mockReset();
    issue.mockReset();
    adjust.mockReset();
    confirmSpy.mockReset();
    confirmSpy.mockReturnValue(true);
  });

  async function render(path: 'receive' | 'issue' | 'adjust' = 'adjust') {
    await TestBed.configureTestingModule({
      imports: [InventoryStockFormPage],
      providers: [
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              routeConfig: { path },
              queryParamMap: { get: () => null },
            },
          },
        },
        {
          provide: AuthService,
          useValue: {
            user: () => ({ role: 'MEMBER' }),
            loadMe: async () => ({ role: 'MEMBER' }),
            logout: async () => undefined,
          },
        },
        {
          provide: InventoryService,
          useValue: { receive, issue, adjust },
        },
        {
          provide: ProductService,
          useValue: {
            searchSkus: async () => ({
              items: [
                {
                  id: 'sku-1',
                  productId: 'p-1',
                  tenantId: 't-1',
                  sellerSkuCode: 'TEE-BLK-M',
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
                  id: 'wh-1',
                  tenantId: 't-1',
                  name: 'Delhi Main',
                  code: 'DEL-MAIN',
                  description: null,
                  addressLine1: 'a',
                  addressLine2: null,
                  city: 'New Delhi',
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
    const fixture = TestBed.createComponent(InventoryStockFormPage);
    fixture.detectChanges();
    await fixture.componentInstance.ngOnInit();
    fixture.detectChanges();
    return fixture;
  }

  it('shows client validation before adjusting stock', async () => {
    const fixture = await render('adjust');
    await fixture.componentInstance.submit();
    fixture.detectChanges();
    expect(fixture.componentInstance.error()).toBe('Fix the highlighted fields before continuing');
    expect(fixture.componentInstance.fieldError('skuId')).toBe('Choose a SKU');
    expect(adjust).not.toHaveBeenCalled();
  });

  it('requires an adjustment reason', async () => {
    const fixture = await render('adjust');
    fixture.componentInstance.skuId = 'sku-1';
    fixture.componentInstance.warehouseId = 'wh-1';
    fixture.componentInstance.quantity = '3';
    fixture.componentInstance.direction = 'ADJUSTMENT_OUT';
    await fixture.componentInstance.submit();
    expect(fixture.componentInstance.fieldError('reason')).toBe('Adjustment reason is required');
    expect(adjust).not.toHaveBeenCalled();
  });

  it('submits a confirmed stock adjustment with SKU and warehouse in the confirm copy', async () => {
    adjust.mockResolvedValue({ id: 'bal-1' });
    const fixture = await render('adjust');
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    fixture.componentInstance.skuId = 'sku-1';
    fixture.componentInstance.warehouseId = 'wh-1';
    fixture.componentInstance.quantity = '3';
    fixture.componentInstance.direction = 'ADJUSTMENT_IN';
    fixture.componentInstance.reason = 'Cycle count';
    await fixture.componentInstance.submit();
    expect(confirmSpy).toHaveBeenCalledWith(expect.stringContaining('TEE-BLK-M'));
    expect(confirmSpy).toHaveBeenCalledWith(expect.stringContaining('DEL-MAIN'));
    expect(adjust).toHaveBeenCalledWith({
      skuId: 'sku-1',
      warehouseId: 'wh-1',
      quantity: 3,
      direction: 'ADJUSTMENT_IN',
      reason: 'Cycle count',
      referenceId: undefined,
    });
    expect(navigate).toHaveBeenCalled();
  });

  it('surfaces API errors', async () => {
    adjust.mockRejectedValue(new HttpErrorResponse({ error: { error: 'Insufficient available stock' }, status: 400 }));
    const fixture = await render('adjust');
    fixture.componentInstance.skuId = 'sku-1';
    fixture.componentInstance.warehouseId = 'wh-1';
    fixture.componentInstance.quantity = '3';
    fixture.componentInstance.direction = 'ADJUSTMENT_OUT';
    fixture.componentInstance.reason = 'Damage';
    await fixture.componentInstance.submit();
    expect(fixture.componentInstance.error()).toBe('Insufficient available stock');
  });
});
