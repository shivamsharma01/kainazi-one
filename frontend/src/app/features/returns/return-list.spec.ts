import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ReturnListPage } from './return-list';
import { ReturnPage, ReturnSummary } from './returns.models';
import { ReturnsService } from './returns.service';

const summary: ReturnSummary = {
  id: 'r1',
  orderId: 'o1',
  orderNumber: 'ORD-1',
  returnNumber: 'RET-1',
  returnType: 'CUSTOMER_RETURN',
  status: 'REQUESTED',
  reason: 'Damaged on arrival',
  fulfillmentId: null,
  shipmentId: null,
  requestedQuantity: 2,
  receivedQuantity: 0,
  restockedQuantity: 0,
  createdAt: '',
  updatedAt: '',
};

function pageOf(items: ReturnSummary[], totalPages = items.length ? 1 : 0): ReturnPage {
  return { items, page: 0, size: 20, totalItems: items.length, totalPages };
}

describe('ReturnListPage', () => {
  async function render(list: ReturnsService['list']) {
    await TestBed.configureTestingModule({
      imports: [ReturnListPage],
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
        { provide: ReturnsService, useValue: { list } },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(ReturnListPage);
    fixture.detectChanges();
    await fixture.componentInstance.load();
    fixture.detectChanges();
    return fixture;
  }

  it('lists returns with status badge, detail link and create buttons', async () => {
    const fixture = await render(vi.fn(async () => pageOf([summary])));
    const el: HTMLElement = fixture.nativeElement;
    expect(el.textContent).toContain('RET-1');
    expect(el.querySelector('.status')?.textContent).toContain('REQUESTED');
    expect(el.querySelector('a[href="/returns/r1"]')).toBeTruthy();
    expect(el.querySelector('a[href="/returns/new"]')).toBeTruthy();
    expect(el.querySelector('a[href="/returns/rto"]')).toBeTruthy();
    expect(el.querySelector('nav a[href="/returns"]')).toBeTruthy();
  });

  it('passes filters to the service', async () => {
    const list = vi.fn(async () => pageOf([summary]));
    const fixture = await render(list);
    const page = fixture.componentInstance;
    page.q = 'RET';
    page.returnType = 'RTO';
    page.statusFilter = 'APPROVED';
    page.warehouseId = 'w1';
    page.fromDate = '2026-01-01';
    page.toDate = '2026-01-31';
    await page.search();
    expect(list).toHaveBeenLastCalledWith(
      {
        q: 'RET',
        returnType: 'RTO',
        status: 'APPROVED',
        warehouseId: 'w1',
        fromDate: '2026-01-01',
        toDate: '2026-01-31',
      },
      0,
      20,
    );
  });

  it('rejects an inverted date range without calling the API', async () => {
    const list = vi.fn(async () => pageOf([summary]));
    const fixture = await render(list);
    list.mockClear();
    fixture.componentInstance.fromDate = '2026-02-01';
    fixture.componentInstance.toDate = '2026-01-01';
    await fixture.componentInstance.search();
    expect(list).not.toHaveBeenCalled();
    expect(fixture.componentInstance.error()).toContain('From date');
  });

  it('paginates and resets filters', async () => {
    const list = vi.fn(async () => pageOf([summary], 3));
    const fixture = await render(list);
    await fixture.componentInstance.load(1);
    expect(list).toHaveBeenLastCalledWith(expect.anything(), 1, 20);
    fixture.componentInstance.statusFilter = 'COMPLETED';
    await fixture.componentInstance.reset();
    expect(fixture.componentInstance.statusFilter).toBe('');
    expect(list).toHaveBeenLastCalledWith(expect.objectContaining({ status: '' }), 0, 20);
  });

  it('shows empty and error states', async () => {
    const empty = await render(async () => pageOf([]));
    expect(empty.nativeElement.textContent).toContain('No returns found');
    TestBed.resetTestingModule();
    const failed = await render(async () => {
      throw new Error('network');
    });
    expect(failed.nativeElement.textContent).toContain('Could not load returns');
  });
});
