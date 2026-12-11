import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { BehaviorSubject } from 'rxjs';
import { AuthService } from '../../core/auth.service';
import { InventoryMovementsPage } from './inventory-movements';
import { InventoryMovement, InventoryMovementPage } from './inventory.models';
import { InventoryService } from './inventory.service';

const movement: InventoryMovement = {
  id: 'm-1',
  tenantId: 't-1',
  skuId: 'sku-1',
  sellerSkuCode: 'TEE-BLK-M',
  warehouseId: 'wh-1',
  warehouseCode: 'DEL-MAIN',
  balanceId: 'bal-1',
  movementType: 'STOCK_IN',
  quantity: 5,
  onHandBefore: 0,
  onHandAfter: 5,
  reservedBefore: 0,
  reservedAfter: 0,
  reason: 'Opening',
  referenceId: 'PO-1',
  performedByUserId: 'u-1',
  createdAt: '2026-12-11T00:00:00Z',
};

function pageOf(items: InventoryMovement[]): InventoryMovementPage {
  return { items, page: 0, size: 20, totalItems: items.length, totalPages: items.length ? 1 : 0 };
}

describe('InventoryMovementsPage', () => {
  const queryParams = new BehaviorSubject(convertToParamMap({}));

  async function render(listMovements: InventoryService['listMovements']) {
    await TestBed.configureTestingModule({
      imports: [InventoryMovementsPage],
      providers: [
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            queryParamMap: queryParams.asObservable(),
            snapshot: { queryParamMap: queryParams.value },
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
        { provide: InventoryService, useValue: { listMovements } },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(InventoryMovementsPage);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    queryParams.next(convertToParamMap({}));
  });

  it('shows loading and then movement history', async () => {
    let resolveList: (page: InventoryMovementPage) => void = () => undefined;
    const fixture = await render(
      () =>
        new Promise<InventoryMovementPage>((resolve) => {
          resolveList = resolve;
        }),
    );
    expect(fixture.nativeElement.textContent).toContain('Loading movements');
    resolveList(pageOf([movement]));
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('STOCK_IN');
    expect(fixture.nativeElement.textContent).toContain('TEE-BLK-M');
    expect(fixture.nativeElement.textContent).toContain('0 → 5');
  });

  it('filters movements by type and reference', async () => {
    const listMovements = vi.fn(async () => pageOf([movement]));
    const fixture = await render(listMovements);
    await fixture.componentInstance.load();
    fixture.componentInstance.skuId = 'sku-1';
    fixture.componentInstance.warehouseId = 'wh-1';
    fixture.componentInstance.movementType = 'STOCK_IN';
    fixture.componentInstance.referenceId = 'PO-1';
    await fixture.componentInstance.load(0);
    expect(listMovements).toHaveBeenCalledWith(
      {
        skuId: 'sku-1',
        warehouseId: 'wh-1',
        movementType: 'STOCK_IN',
        referenceId: 'PO-1',
      },
      0,
      20,
    );
  });

  it('shows an error when history cannot be loaded', async () => {
    const fixture = await render(async () => {
      throw new Error('network');
    });
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Could not load movement history');
  });
});
