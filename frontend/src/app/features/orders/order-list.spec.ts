import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ChannelService } from '../channels/channel.service';
import { WarehouseService } from '../warehouses/warehouse.service';
import { OrderListPage } from './order-list';
import { OrderService } from './order.service';

describe('OrderListPage', () => {
  async function setup(options?: { previewFails?: boolean }) {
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
        {
          id: 'o2',
          channelConnectionId: 'c1',
          channelDisplayName: 'Myntra',
          channelType: 'MYNTRA',
          externalOrderId: 'SO-2',
          internalOrderNumber: 'ORD-2',
          orderSource: 'CHANNEL',
          status: 'NEW',
          orderDate: '2026-01-01T00:00:00Z',
          customerName: 'Buyer',
          currency: 'INR',
          totalAmount: 20,
          itemCount: 1,
          warehouseId: 'w1',
          warehouseName: 'Delhi',
          fulfillmentStatus: null,
          slaDeadline: null,
          slaState: 'NONE',
          exceptionOpen: true,
          batchId: null,
          batchNumber: null,
          createdAt: '2026-01-01T00:00:00Z',
          updatedAt: '2026-01-01T00:00:00Z',
        },
      ],
      page: 0,
      size: 20,
      totalItems: 2,
      totalPages: 1,
    }));
    const previewBulk = options?.previewFails
      ? vi.fn(async () => {
          throw new Error('preview down');
        })
      : vi.fn(async () => ({
          items: [
            { orderId: 'o1', eligible: true, reason: 'Eligible', status: 'NEW' },
            { orderId: 'o2', eligible: false, reason: 'Not eligible', status: 'NEW' },
          ],
          eligibleCount: 1,
          ineligibleCount: 1,
        }));
    const bulkAction = vi.fn(async () => ({
      results: [
        { orderId: 'o1', success: true, message: 'OK', status: 'CONFIRMED' },
        { orderId: 'o2', success: false, message: 'Blocked', status: 'NEW' },
      ],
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
    expect(fixture.componentInstance.bulkResults()?.some((r) => !r.success)).toBe(true);
  });

  it('does not execute when preview fails', async () => {
    const { fixture, bulkAction } = await setup({ previewFails: true });
    fixture.componentInstance.toggle('o1', true);
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    await fixture.componentInstance.bulk('CONFIRM');
    expect(bulkAction).not.toHaveBeenCalled();
    expect(fixture.componentInstance.previewValid()).toBe(false);
    expect(fixture.componentInstance.previewError()).toBeTruthy();
  });

  it('invalidates preview when selection changes', async () => {
    const { fixture } = await setup();
    fixture.componentInstance.toggle('o1', true);
    const ok = await fixture.componentInstance.previewAction('CONFIRM');
    expect(ok).toBe(true);
    expect(fixture.componentInstance.previewValid()).toBe(true);
    fixture.componentInstance.toggle('o2', true);
    expect(fixture.componentInstance.previewValid()).toBe(false);
    expect(fixture.componentInstance.preview()).toBeNull();
  });

  it('distinguishes applied filters from drafts', async () => {
    const { fixture, list } = await setup();
    expect(fixture.componentInstance.showMoreFilters()).toBe(false);
    fixture.componentInstance.showMoreFilters.set(true);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Fewer filters');

    fixture.componentInstance.q = 'SO-1';
    fixture.componentInstance.statusFilter = 'NEW';
    fixture.detectChanges();
    expect(fixture.componentInstance.filtersDirty()).toBe(true);
    expect(fixture.componentInstance.activeFilterChips().some((c) => c.key === 'q')).toBe(false);

    await fixture.componentInstance.search();
    expect(fixture.componentInstance.filtersDirty()).toBe(false);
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

  it('prevents duplicate preview while busy', async () => {
    const { fixture, previewBulk } = await setup();
    fixture.componentInstance.toggle('o1', true);
    let resolvePreview: () => void = () => undefined;
    previewBulk.mockImplementation(
      () =>
        new Promise((resolve) => {
          resolvePreview = () =>
            resolve({
              items: [{ orderId: 'o1', eligible: true, reason: 'Eligible', status: 'NEW' }],
              eligibleCount: 1,
              ineligibleCount: 0,
            });
        }),
    );
    const first = fixture.componentInstance.previewAction('CONFIRM');
    const second = fixture.componentInstance.previewAction('CONFIRM');
    resolvePreview();
    const results = await Promise.all([first, second]);
    expect(previewBulk).toHaveBeenCalledTimes(1);
    expect(results.filter(Boolean)).toHaveLength(1);
  });
});
