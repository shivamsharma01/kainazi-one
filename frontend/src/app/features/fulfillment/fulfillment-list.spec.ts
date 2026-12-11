import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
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
  async function render(list: FulfillmentService['list']) {
    await TestBed.configureTestingModule({
      imports: [FulfillmentListPage],
      providers: [
        provideRouter([]),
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
    await fixture.componentInstance.load();
    fixture.detectChanges();
    return fixture;
  }

  it('lists fulfillments and filters', async () => {
    const list = vi.fn(async () => pageOf([summary]));
    const fixture = await render(list);
    expect(fixture.nativeElement.textContent).toContain('FF-1');
    fixture.componentInstance.statusFilter = 'CREATED';
    await fixture.componentInstance.search();
    expect(list).toHaveBeenCalledWith(expect.objectContaining({ status: 'CREATED' }), 0, 20);
  });

  it('shows an error when listing fails', async () => {
    const fixture = await render(async () => {
      throw new Error('network');
    });
    expect(fixture.nativeElement.textContent).toContain('Could not load fulfillments');
  });
});
