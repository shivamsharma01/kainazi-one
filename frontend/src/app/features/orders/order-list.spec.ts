import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ChannelService } from '../channels/channel.service';
import { OrderListPage } from './order-list';
import { OrderPage, OrderSummary } from './order.models';
import { OrderService } from './order.service';

const order: OrderSummary = {
  id: 'o1',
  channelConnectionId: 'c1',
  channelDisplayName: 'Myntra',
  externalOrderId: null,
  internalOrderNumber: 'ORD-1',
  orderSource: 'MANUAL',
  status: 'NEW',
  orderDate: '2026-12-11T00:00:00Z',
  customerName: 'Buyer',
  currency: 'INR',
  totalAmount: 20,
  itemCount: 1,
  createdAt: '2026-12-11T00:00:00Z',
  updatedAt: '2026-12-11T00:00:00Z',
};

function pageOf(items: OrderSummary[], page = 0, totalPages = 1): OrderPage {
  return { items, page, size: 20, totalItems: items.length, totalPages };
}

describe('OrderListPage', () => {
  const list = vi.fn();
  const bulkAction = vi.fn();
  const confirmSpy = vi.spyOn(window, 'confirm');

  beforeEach(() => {
    list.mockReset();
    bulkAction.mockReset();
    confirmSpy.mockReset();
    confirmSpy.mockReturnValue(true);
    list.mockResolvedValue(pageOf([order]));
  });

  async function render() {
    await TestBed.configureTestingModule({
      imports: [OrderListPage],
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
        { provide: OrderService, useValue: { list, bulkAction } },
        {
          provide: ChannelService,
          useValue: { list: async () => ({ items: [{ id: 'c1', displayName: 'Myntra' }], page: 0, size: 100, totalItems: 1, totalPages: 1 }) },
        },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(OrderListPage);
    fixture.detectChanges();
    await fixture.componentInstance.bootstrap();
    fixture.detectChanges();
    return fixture;
  }

  it('loads and filters orders', async () => {
    const fixture = await render();
    expect(fixture.nativeElement.textContent).toContain('ORD-1');
    fixture.componentInstance.q = 'ORD';
    fixture.componentInstance.statusFilter = 'NEW';
    await fixture.componentInstance.search();
    expect(list).toHaveBeenCalledWith(
      expect.objectContaining({ q: 'ORD', status: 'NEW' }),
      0,
      20,
    );
  });

  it('paginates', async () => {
    list.mockResolvedValue(pageOf([order], 0, 2));
    const fixture = await render();
    await fixture.componentInstance.load(1);
    expect(list).toHaveBeenCalledWith(expect.any(Object), 1, 20);
  });

  it('runs bulk actions and shows results', async () => {
    bulkAction.mockResolvedValue({
      results: [{ orderId: 'o1', success: true, message: 'OK', status: 'CONFIRMED' }],
    });
    const fixture = await render();
    fixture.componentInstance.toggle('o1', true);
    await fixture.componentInstance.bulk('CONFIRM');
    fixture.detectChanges();
    expect(bulkAction).toHaveBeenCalledWith(['o1'], 'CONFIRM', undefined);
    expect(fixture.nativeElement.textContent).toContain('Bulk results');
  });

  it('shows an error when listing fails', async () => {
    list.mockRejectedValue(new Error('network'));
    const fixture = await render();
    fixture.componentInstance.page.set(null);
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Could not load orders');
  });
});
