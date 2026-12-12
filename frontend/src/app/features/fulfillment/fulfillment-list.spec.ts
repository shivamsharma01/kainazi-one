import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { FulfillmentListPage } from './fulfillment-list';
import { FulfillmentPage, FulfillmentSummary } from './fulfillment.models';
import { FulfillmentService } from './fulfillment.service';

const summary: FulfillmentSummary = {
  id: 'f1',
  orderId: 'o1',
  orderNumber: 'ORD-1',
  fulfillmentNumber: 'FF-1',
  status: 'CREATED',
  requestedQuantity: 2,
  pickedQuantity: 0,
  packedQuantity: 0,
  dispatchedQuantity: 0,
  createdAt: '',
  updatedAt: '',
};

function pageOf(items: FulfillmentSummary[]): FulfillmentPage {
  return { items, page: 0, size: 20, totalItems: items.length, totalPages: items.length ? 1 : 0 };
}

describe('FulfillmentListPage', () => {
  async function render(
    list: FulfillmentService['list'],
    query: Record<string, string> = {},
  ) {
    await TestBed.configureTestingModule({
      imports: [FulfillmentListPage],
      providers: [
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: { queryParamMap: convertToParamMap(query) },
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
        { provide: FulfillmentService, useValue: { list, create: vi.fn() } },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(FulfillmentListPage);
    fixture.detectChanges();
    await fixture.componentInstance.ngOnInit();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture;
  }

  it('lists fulfillments and resets to page 0 on filter change', async () => {
    const list = vi.fn(async () => pageOf([summary]));
    const fixture = await render(list);
    expect(fixture.nativeElement.textContent).toContain('FF-1');
    expect(fixture.nativeElement.textContent).toContain('1 fulfillment');
    fixture.componentInstance.statusFilter = 'CREATED';
    await fixture.componentInstance.search();
    expect(list).toHaveBeenCalledWith(expect.objectContaining({ status: 'CREATED' }), 0, 20);
  });

  it('applies warehouse and status query params from the route', async () => {
    const list = vi.fn(async () => pageOf([summary]));
    await render(list, { warehouseId: 'w1', status: 'PACKED' });
    expect(list).toHaveBeenCalledWith(
      expect.objectContaining({ warehouseId: 'w1', status: 'PACKED' }),
      0,
      20,
    );
  });

  it('does not present stale fulfillments after a failed search', async () => {
    let fail = false;
    const list = vi.fn(async () => {
      if (fail) {
        throw new Error('network');
      }
      return pageOf([summary]);
    });
    const fixture = await render(list);
    expect(fixture.nativeElement.textContent).toContain('FF-1');
    fail = true;
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.componentInstance.page()).toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain('FF-1');
    expect(fixture.nativeElement.textContent).toContain('Could not load fulfillments');
  });

  it('shows filtered-zero distinctly', async () => {
    const fixture = await render(async () => pageOf([]));
    expect(fixture.nativeElement.textContent).toContain('No fulfillments for these filters.');
  });
});
