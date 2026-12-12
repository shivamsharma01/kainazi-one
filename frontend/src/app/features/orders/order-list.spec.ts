import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ChannelService } from '../channels/channel.service';
import { WarehouseService } from '../warehouses/warehouse.service';
import { OrderListPage } from './order-list';
import { OrderService } from './order.service';

describe('OrderListPage', () => {
  it('loads enriched filters and supports bulk preview confirmation', async () => {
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
          useValue: { list: async () => ({ items: [], page: 0, size: 100, totalItems: 0, totalPages: 0 }) },
        },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(OrderListPage);
    await fixture.componentInstance.bootstrap();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('ORD-1');
    expect(fixture.nativeElement.textContent).toContain('MYNTRA');
    fixture.componentInstance.toggle('o1', true);
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    await fixture.componentInstance.bulk('CONFIRM');
    expect(previewBulk).toHaveBeenCalled();
    expect(bulkAction).toHaveBeenCalled();
  });
});
