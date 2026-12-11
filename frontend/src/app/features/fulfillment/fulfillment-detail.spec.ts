import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { FulfillmentDetailPage } from './fulfillment-detail';
import { FulfillmentDetail } from './fulfillment.models';
import { FulfillmentService } from './fulfillment.service';

const detail: FulfillmentDetail = {
  id: 'f1',
  tenantId: 't1',
  orderId: 'o1',
  orderNumber: 'ORD-1',
  fulfillmentNumber: 'FF-1',
  status: 'PICKED',
  items: [
    {
      id: 'fi1',
      orderItemId: 'oi1',
      skuId: 's1',
      warehouseId: 'w1',
      requestedQuantity: 2,
      pickedQuantity: 2,
      packedQuantity: 0,
      dispatchedQuantity: 0,
    },
  ],
  pickTasks: [
    {
      id: 'pt1',
      fulfillmentId: 'f1',
      fulfillmentItemId: 'fi1',
      warehouseId: 'w1',
      skuId: 's1',
      requestedQuantity: 2,
      pickedQuantity: 1,
      status: 'IN_PROGRESS',
      assignedUserId: null,
      completedAt: null,
    },
  ],
  packages: [
    {
      id: 'p1',
      fulfillmentId: 'f1',
      packageReference: 'BOX-1',
      weightKg: 1,
      lengthCm: null,
      widthCm: null,
      heightCm: null,
      status: 'PACKED',
      items: [{ id: 'pi1', fulfillmentItemId: 'fi1', quantity: 2 }],
      createdAt: '',
      updatedAt: '',
    },
  ],
  shipments: [],
  createdAt: '',
  updatedAt: '',
};

describe('FulfillmentDetailPage', () => {
  const get = vi.fn();
  const history = vi.fn();
  const pick = vi.fn();
  const completePick = vi.fn();
  const createPackage = vi.fn();
  const addPackageItem = vi.fn();
  const pack = vi.fn();
  const dispatch = vi.fn();
  const confirmSpy = vi.spyOn(window, 'confirm');

  beforeEach(() => {
    get.mockReset();
    history.mockReset();
    pick.mockReset();
    completePick.mockReset();
    createPackage.mockReset();
    addPackageItem.mockReset();
    pack.mockReset();
    dispatch.mockReset();
    confirmSpy.mockReset();
    confirmSpy.mockReturnValue(true);
    get.mockResolvedValue(detail);
    history.mockResolvedValue([]);
  });

  async function render() {
    await TestBed.configureTestingModule({
      imports: [FulfillmentDetailPage],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => 'f1' } } } },
        {
          provide: AuthService,
          useValue: {
            user: () => ({ role: 'MEMBER' }),
            loadMe: async () => ({ role: 'MEMBER' }),
            logout: async () => undefined,
          },
        },
        {
          provide: FulfillmentService,
          useValue: { get, history, pick, completePick, createPackage, addPackageItem, pack, dispatch },
        },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(FulfillmentDetailPage);
    fixture.detectChanges();
    await fixture.componentInstance.ngOnInit();
    fixture.detectChanges();
    return fixture;
  }

  it('renders fulfillment detail and pick tasks', async () => {
    const fixture = await render();
    expect(fixture.nativeElement.textContent).toContain('FF-1');
    expect(fixture.nativeElement.textContent).toContain('BOX-1');
  });

  it('records a short pick with confirmation', async () => {
    pick.mockResolvedValue({ ...detail.pickTasks[0], pickedQuantity: 1 });
    const fixture = await render();
    fixture.componentInstance.pickQuantities['pt1'] = '1';
    await fixture.componentInstance.recordPick('pt1');
    expect(confirmSpy).toHaveBeenCalled();
    expect(pick).toHaveBeenCalledWith('pt1', 1);
  });

  it('dispatches a packed package', async () => {
    dispatch.mockResolvedValue({
      id: 'sh1',
      fulfillmentId: 'f1',
      packageId: 'p1',
      shipmentReference: 'SHP-1',
      carrierName: null,
      trackingNumber: null,
      status: 'DISPATCHED',
      dispatchedAt: '',
      createdAt: '',
    });
    const fixture = await render();
    await fixture.componentInstance.dispatch('p1');
    expect(dispatch).toHaveBeenCalled();
    expect(fixture.componentInstance.message()).toContain('SHP-1');
  });

  it('shows dispatch errors', async () => {
    dispatch.mockRejectedValue(new HttpErrorResponse({ error: { error: 'Package has already been dispatched' }, status: 409 }));
    const fixture = await render();
    await fixture.componentInstance.dispatch('p1');
    expect(fixture.componentInstance.error()).toBe('Package has already been dispatched');
  });
});
