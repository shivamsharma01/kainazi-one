import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ProductService } from '../products/product.service';
import { WarehouseService } from '../warehouses/warehouse.service';
import { InventoryReservationsPage } from './inventory-reservations';
import { InventoryService } from './inventory.service';

describe('InventoryReservationsPage', () => {
  const reserve = vi.fn();
  const release = vi.fn();
  const confirmSpy = vi.spyOn(window, 'confirm');

  beforeEach(() => {
    reserve.mockReset();
    release.mockReset();
    confirmSpy.mockReset();
    confirmSpy.mockReturnValue(true);
  });

  async function render() {
    await TestBed.configureTestingModule({
      imports: [InventoryReservationsPage],
      providers: [
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { queryParamMap: { get: () => null } } },
        },
        {
          provide: AuthService,
          useValue: {
            user: () => ({ role: 'MEMBER' }),
            loadMe: async () => ({ role: 'MEMBER' }),
            logout: async () => undefined,
          },
        },
        { provide: InventoryService, useValue: { reserve, release } },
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
    const fixture = TestBed.createComponent(InventoryReservationsPage);
    fixture.detectChanges();
    await fixture.componentInstance.ngOnInit();
    return fixture;
  }

  it('validates reserve requests before calling the API', async () => {
    const fixture = await render();
    await fixture.componentInstance.reserve();
    expect(fixture.componentInstance.error()).toBe('Choose a SKU');
    expect(reserve).not.toHaveBeenCalled();
  });

  it('reserves and releases stock for a reference', async () => {
    reserve.mockResolvedValue({
      id: 'res-1',
      tenantId: 't-1',
      skuId: 'sku-1',
      warehouseId: 'wh-1',
      balanceId: 'bal-1',
      referenceId: 'ORDER-1',
      quantity: 2,
      status: 'ACTIVE',
      createdAt: '',
      updatedAt: '',
    });
    release.mockResolvedValue({
      id: 'res-1',
      tenantId: 't-1',
      skuId: 'sku-1',
      warehouseId: 'wh-1',
      balanceId: 'bal-1',
      referenceId: 'ORDER-1',
      quantity: 2,
      status: 'RELEASED',
      createdAt: '',
      updatedAt: '',
    });
    const fixture = await render();
    fixture.componentInstance.skuId = 'sku-1';
    fixture.componentInstance.warehouseId = 'wh-1';
    fixture.componentInstance.quantity = '2';
    fixture.componentInstance.referenceId = 'ORDER-1';
    await fixture.componentInstance.reserve();
    expect(reserve).toHaveBeenCalledWith({
      skuId: 'sku-1',
      warehouseId: 'wh-1',
      quantity: 2,
      referenceId: 'ORDER-1',
      reason: undefined,
    });
    expect(fixture.componentInstance.message()).toContain('Reserved 2');
    await fixture.componentInstance.release();
    expect(release).toHaveBeenCalledWith({
      skuId: 'sku-1',
      warehouseId: 'wh-1',
      referenceId: 'ORDER-1',
      reason: undefined,
    });
    expect(fixture.componentInstance.message()).toContain('Released reservation ORDER-1');
  });

  it('shows API errors for failed reservations', async () => {
    reserve.mockRejectedValue(
      new HttpErrorResponse({ error: { error: 'Insufficient available stock' }, status: 400 }),
    );
    const fixture = await render();
    fixture.componentInstance.skuId = 'sku-1';
    fixture.componentInstance.warehouseId = 'wh-1';
    fixture.componentInstance.quantity = '99';
    fixture.componentInstance.referenceId = 'ORDER-2';
    await fixture.componentInstance.reserve();
    expect(fixture.componentInstance.error()).toBe('Insufficient available stock');
  });
});
