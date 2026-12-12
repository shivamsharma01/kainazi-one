import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ChannelService } from '../channels/channel.service';
import { WarehouseService } from '../warehouses/warehouse.service';
import { OrderListPage } from './order-list';
import { OrderService } from './order.service';

describe('OrderListPage', () => {
  async function setup() {
    const list = vi.fn(async () => ({
      items: [
        {
          id: 'o1',
          channelConnectionId: 'c1',
          channelDisplayName: 'Myntra',
          channelType: 'MYNTRA',
          externalOrderId: 'SO-1',
          internalOrderNumber: 'ORD-1',
          orderSource: 'CHANNEL',
          status: 'NEW',
          orderDate: '2026-01-01T00:00:00Z',
          customerName: 'Buyer',
          currency: 'INR',
          totalAmount: 10,
          itemCount: 1,
          warehouseId: 'w1',
          warehouseName: 'Delhi',
          fulfillmentStatus: null,
          slaDeadline: null,
          slaState: 'NONE',
          exceptionOpen: false,
          batchId: null,
          batchNumber: null,
          createdAt: '2026-01-01T00:00:00Z',
          updatedAt: '2026-01-01T00:00:00Z',
        },
      ],
      page: 0,
      size: 20,
      totalItems: 1,
      totalPages: 1,
    }));
    const previewBulk = vi.fn(async () => ({
      items: [{ orderId: 'o1', eligible: true, reason: 'Eligible', status: 'NEW' }],
      eligibleCount: 1,
      ineligibleCount: 0,
    }));
    const bulkAction = vi.fn(async () => ({
      results: [{ orderId: 'o1', success: true, message: 'OK', status: 'CONFIRMED' }],
    }));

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
        {
          provide: OrderService,
          useValue: { list, previewBulk, bulkAction },
        },
        {
          provide: ChannelService,
          useValue: { list: async () => ({ items: [], page: 0, size: 100, totalItems: 0, totalPages: 0 }) },
        },
        {
          provide: WarehouseService,
          useValue: {
            list: async () => ({
              items: [{ id: 'w1', name: 'Delhi' }],
              page: 0,
              size: 100,
              totalItems: 1,
              totalPages: 1,
            }),
          },
        },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(OrderListPage);
    await fixture.componentInstance.bootstrap();
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, list, previewBulk, bulkAction };
  }

  it('loads enriched filters and supports bulk preview confirmation', async () => {
    const { fixture, previewBulk, bulkAction } = await setup();
    expect(fixture.nativeElement.textContent).toContain('ORD-1');
    expect(fixture.nativeElement.textContent).toContain('MYNTRA');
    fixture.componentInstance.toggle('o1', true);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('1 selected');
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    await fixture.componentInstance.bulk('CONFIRM');
    expect(previewBulk).toHaveBeenCalled();
    expect(bulkAction).toHaveBeenCalled();
  });

  it('collapses more filters and resets applied filters', async () => {
    const { fixture, list } = await setup();
    expect(fixture.componentInstance.showMoreFilters()).toBe(false);
    fixture.componentInstance.showMoreFilters.set(true);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Fewer filters');

    fixture.componentInstance.q = 'SO-1';
    fixture.componentInstance.statusFilter = 'NEW';
    fixture.detectChanges();
    expect(fixture.componentInstance.activeFilterChips().some((c) => c.key === 'q')).toBe(true);

    await fixture.componentInstance.resetFilters();
    expect(fixture.componentInstance.q).toBe('');
    expect(fixture.componentInstance.statusFilter).toBe('');
    expect(list.mock.calls.length).toBeGreaterThan(1);
  });

  it('requires confirmation before cancel bulk action', async () => {
    const { fixture, bulkAction } = await setup();
    fixture.componentInstance.toggle('o1', true);
    fixture.componentInstance.cancelReason = 'customer request';
    vi.spyOn(window, 'confirm').mockReturnValue(false);
    await fixture.componentInstance.bulk('CANCEL');
    expect(bulkAction).not.toHaveBeenCalled();
  });
});
