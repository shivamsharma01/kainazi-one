import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ReturnCreatePage, validateReturnQuantities } from './return-create';
import { Eligibility } from './returns.models';
import { ReturnsService } from './returns.service';

const eligibility: Eligibility = {
  orderId: 'o1',
  orderNumber: 'ORD-1',
  items: [
    {
      orderItemId: 'oi1',
      skuId: 's1',
      warehouseId: 'w1',
      orderedQuantity: 5,
      dispatchedQuantity: 4,
      alreadyReturnedQuantity: 1,
      eligibleQuantity: 3,
    },
    {
      orderItemId: 'oi2',
      skuId: 's2',
      warehouseId: 'w1',
      orderedQuantity: 1,
      dispatchedQuantity: 0,
      alreadyReturnedQuantity: 0,
      eligibleQuantity: 0,
    },
  ],
};

describe('validateReturnQuantities', () => {
  it('accepts quantities within eligibility and skips blanks/zeros', () => {
    const result = validateReturnQuantities(eligibility, { oi1: '2', oi2: '0' });
    expect(result.error).toBeNull();
    expect(result.items).toEqual([{ orderItemId: 'oi1', quantity: 2 }]);
  });

  it('rejects quantities above eligibility', () => {
    expect(validateReturnQuantities(eligibility, { oi1: '4' }).error).toContain('exceeds eligible');
  });

  it('rejects non-integers, negatives and empty selections', () => {
    expect(validateReturnQuantities(eligibility, { oi1: '1.5' }).error).toContain('whole numbers');
    expect(validateReturnQuantities(eligibility, { oi1: '-1' }).error).toContain('whole numbers');
    expect(validateReturnQuantities(eligibility, {}).error).toContain('at least one');
  });
});

describe('ReturnCreatePage', () => {
  const getEligibility = vi.fn();
  const createCustomerReturn = vi.fn();
  const createRto = vi.fn();

  beforeEach(() => {
    getEligibility.mockReset();
    createCustomerReturn.mockReset();
    createRto.mockReset();
    getEligibility.mockResolvedValue(eligibility);
  });

  async function render(path: string, query: Record<string, string> = {}) {
    await TestBed.configureTestingModule({
      imports: [ReturnCreatePage],
      providers: [
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: { routeConfig: { path }, queryParamMap: { get: (key: string) => query[key] ?? null } },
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
        {
          provide: ReturnsService,
          useValue: { eligibility: getEligibility, createCustomerReturn, createRto },
        },
      ],
    }).compileComponents();
    const router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const fixture = TestBed.createComponent(ReturnCreatePage);
    fixture.detectChanges();
    await fixture.componentInstance.ngOnInit();
    fixture.detectChanges();
    return { fixture, router };
  }

  it('loads eligibility for an order and renders item quantities', async () => {
    const { fixture } = await render('returns/new');
    fixture.componentInstance.orderId = ' o1 ';
    await fixture.componentInstance.loadEligibility();
    fixture.detectChanges();
    expect(getEligibility).toHaveBeenCalledWith('o1');
    expect(fixture.nativeElement.textContent).toContain('ORD-1');
    expect(fixture.nativeElement.querySelectorAll('input[type="number"]').length).toBe(2);
  });

  it('requires an order id before loading eligibility', async () => {
    const { fixture } = await render('returns/new');
    await fixture.componentInstance.loadEligibility();
    expect(getEligibility).not.toHaveBeenCalled();
    expect(fixture.componentInstance.error()).toBe('Enter an order id');
  });

  it('validates reason and quantities against eligibility before submitting', async () => {
    const { fixture } = await render('returns/new');
    const page = fixture.componentInstance;
    page.orderId = 'o1';
    await page.loadEligibility();

    page.quantities = { oi1: '1' };
    await page.submitCustomerReturn();
    expect(page.error()).toBe('Reason is required');

    page.reason = 'Wrong size';
    page.quantities = { oi1: '4' };
    await page.submitCustomerReturn();
    expect(page.error()).toContain('exceeds eligible');

    page.quantities = {};
    await page.submitCustomerReturn();
    expect(page.error()).toContain('at least one');
    expect(createCustomerReturn).not.toHaveBeenCalled();
  });

  it('submits a customer return and navigates to the detail page', async () => {
    createCustomerReturn.mockResolvedValue({ id: 'r1', returnNumber: 'RET-1' });
    const { fixture, router } = await render('returns/new');
    const page = fixture.componentInstance;
    page.orderId = 'o1';
    await page.loadEligibility();
    page.quantities = { oi1: '2' };
    page.itemReasons = { oi1: 'Torn' };
    page.reason = ' Wrong size ';
    page.notes = ' ';
    await page.submitCustomerReturn();
    expect(createCustomerReturn).toHaveBeenCalledWith('o1', {
      reason: 'Wrong size',
      notes: undefined,
      fulfillmentId: undefined,
      items: [{ orderItemId: 'oi1', quantity: 2, reason: 'Torn' }],
    });
    expect(router.navigate).toHaveBeenCalledWith(['/returns', 'r1']);
  });

  it('surfaces API errors on submit', async () => {
    createCustomerReturn.mockRejectedValue(
      new HttpErrorResponse({ error: { error: 'Return quantity exceeds eligible dispatched quantity' }, status: 409 }),
    );
    const { fixture } = await render('returns/new');
    const page = fixture.componentInstance;
    page.orderId = 'o1';
    await page.loadEligibility();
    page.quantities = { oi1: '1' };
    page.reason = 'Changed mind';
    await page.submitCustomerReturn();
    expect(page.error()).toBe('Return quantity exceeds eligible dispatched quantity');
  });

  it('prefills the order from the query string', async () => {
    const { fixture } = await render('returns/new', { orderId: 'o1' });
    expect(getEligibility).toHaveBeenCalledWith('o1');
    expect(fixture.componentInstance.eligibility()).toEqual(eligibility);
  });

  describe('RTO mode', () => {
    it('requires shipment id and reason', async () => {
      const { fixture } = await render('returns/rto');
      const page = fixture.componentInstance;
      expect(page.rtoMode()).toBe(true);
      await page.submitRto();
      expect(page.error()).toBe('Shipment id is required');
      page.shipmentId = 'sh1';
      await page.submitRto();
      expect(page.error()).toBe('Reason is required');
      expect(createRto).not.toHaveBeenCalled();
    });

    it('validates optional item rows', async () => {
      const { fixture } = await render('returns/rto');
      const page = fixture.componentInstance;
      page.shipmentId = 'sh1';
      page.reason = 'Refused';
      page.addRtoRow();
      page.rtoRows.update((rows) => rows.map((row) => ({ ...row, orderItemId: '', quantity: '0' })));
      await page.submitRto();
      expect(page.error()).toContain('order item id');
      expect(createRto).not.toHaveBeenCalled();
    });

    it('submits a whole-shipment RTO without items', async () => {
      createRto.mockResolvedValue({ id: 'r2', returnNumber: 'RET-2' });
      const { fixture, router } = await render('returns/rto');
      const page = fixture.componentInstance;
      page.shipmentId = ' sh1 ';
      page.reason = 'Customer refused';
      await page.submitRto();
      expect(createRto).toHaveBeenCalledWith('sh1', {
        reason: 'Customer refused',
        notes: undefined,
        items: undefined,
      });
      expect(router.navigate).toHaveBeenCalledWith(['/returns', 'r2']);
    });

    it('submits partial item quantities', async () => {
      createRto.mockResolvedValue({ id: 'r3', returnNumber: 'RET-3' });
      const { fixture } = await render('returns/rto');
      const page = fixture.componentInstance;
      page.shipmentId = 'sh1';
      page.reason = 'Undeliverable';
      page.addRtoRow();
      page.rtoRows.update((rows) => [{ orderItemId: 'oi1', quantity: '2', reason: '' }, ...rows.slice(1)]);
      await page.submitRto();
      expect(createRto).toHaveBeenCalledWith('sh1', {
        reason: 'Undeliverable',
        notes: undefined,
        items: [{ orderItemId: 'oi1', quantity: 2, reason: undefined }],
      });
    });
  });
});
