import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { BehaviorSubject } from 'rxjs';
import { AuthService } from '../../core/auth.service';
import { ProductService } from '../products/product.service';
import { WarehouseService } from '../warehouses/warehouse.service';
import { InventoryListPage } from './inventory-list';
import { InventoryBalance, InventoryBalancePage } from './inventory.models';
import { InventoryService } from './inventory.service';

const balance: InventoryBalance = {
  id: '11111111-1111-1111-1111-111111111111',
  tenantId: '22222222-2222-2222-2222-222222222222',
  skuId: '33333333-3333-3333-3333-333333333333',
  sellerSkuCode: 'TEE-BLK-M',
  warehouseId: '44444444-4444-4444-4444-444444444444',
  warehouseCode: 'DEL-MAIN',
  warehouseName: 'Delhi Main',
  onHandQuantity: 10,
  reservedQuantity: 2,
  availableQuantity: 8,
  createdAt: '2026-12-11T00:00:00Z',
  updatedAt: '2026-12-11T00:00:00Z',
};

function pageOf(items: InventoryBalance[]): InventoryBalancePage {
  return { items, page: 0, size: 20, totalItems: items.length, totalPages: items.length ? 1 : 0 };
}

describe('InventoryListPage', () => {
  const queryParams = new BehaviorSubject(convertToParamMap({}));
  const pathParams = new BehaviorSubject(convertToParamMap({}));

  async function render(listBalances: InventoryService['listBalances']) {
    await TestBed.configureTestingModule({
      imports: [InventoryListPage],
      providers: [
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            paramMap: pathParams.asObservable(),
            queryParamMap: queryParams.asObservable(),
            snapshot: {
              paramMap: pathParams.value,
              queryParamMap: queryParams.value,
            },
          },
        },
        {
          provide: AuthService,
          useValue: {
            user: () => ({ role: 'OWNER' }),
            loadMe: async () => ({ role: 'OWNER' }),
            logout: async () => undefined,
          },
        },
        { provide: InventoryService, useValue: { listBalances } },
        {
          provide: ProductService,
          useValue: {
            searchSkus: async () => ({ items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 }),
          },
        },
        {
          provide: WarehouseService,
          useValue: {
            list: async () => ({ items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 }),
          },
        },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(InventoryListPage);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    queryParams.next(convertToParamMap({}));
    pathParams.next(convertToParamMap({}));
  });

  it('shows a loading state before balances arrive', async () => {
    let resolveList: (page: InventoryBalancePage) => void = () => undefined;
    const fixture = await render(
      () =>
        new Promise<InventoryBalancePage>((resolve) => {
          resolveList = resolve;
        }),
    );
    expect(fixture.nativeElement.textContent).toContain('Loading inventory');
    resolveList(pageOf([]));
    await fixture.whenStable();
  });

  it('renders balances and quantity columns', async () => {
    const fixture = await render(async () => pageOf([balance]));
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('TEE-BLK-M');
    expect(fixture.nativeElement.textContent).toContain('DEL-MAIN');
    expect(fixture.nativeElement.textContent).toContain('10');
    expect(fixture.nativeElement.textContent).toContain('2');
    expect(fixture.nativeElement.textContent).toContain('8');
  });

  it('filters by sku and warehouse ids', async () => {
    const listBalances = vi.fn(async () => pageOf([balance]));
    const fixture = await render(listBalances);
    await fixture.whenStable();
    // Avoid route-subscription races: set resolved filters directly then load once.
    const page = fixture.componentInstance;
    page.skuQuery = balance.skuId;
    page.warehouseQuery = balance.warehouseId;
    listBalances.mockClear();
    await page.load(0);
    expect(listBalances).toHaveBeenCalledTimes(1);
    expect(listBalances).toHaveBeenCalledWith(
      { skuId: balance.skuId, warehouseId: balance.warehouseId },
      0,
      20,
    );
  });

  it('shows an error when listing fails', async () => {
    const fixture = await render(async () => {
      throw new Error('network');
    });
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('network');
    expect(fixture.nativeElement.textContent).toContain('Retry');
  });

  it('does not present stale balances after a failed query', async () => {
    let failNext = false;
    const listBalances = vi.fn(async () => {
      if (failNext) {
        throw new Error('network');
      }
      return pageOf([balance]);
    });
    const fixture = await render(listBalances);
    await fixture.whenStable();
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('TEE-BLK-M');

    failNext = true;
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.componentInstance.page()).toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain('TEE-BLK-M');
    expect(fixture.nativeElement.textContent).toContain('network');
  });

  it('retries a failed inventory query', async () => {
    let failNext = true;
    const listBalances = vi.fn(async () => {
      if (failNext) {
        throw new Error('network');
      }
      return pageOf([balance]);
    });
    const fixture = await render(listBalances);
    await fixture.whenStable();
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.componentInstance.page()).toBeNull();

    failNext = false;
    await fixture.componentInstance.retry();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('TEE-BLK-M');
    expect(listBalances.mock.calls.length).toBeGreaterThanOrEqual(2);
  });

  it('shows empty state when there are no balances', async () => {
    const fixture = await render(async () => pageOf([]));
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No inventory balances for these filters.');
  });
});
