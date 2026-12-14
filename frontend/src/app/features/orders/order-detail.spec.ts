import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { OrderDetailPage } from './order-detail';
import { OrderOpsService } from './order-ops.service';
import { OrderDetail } from './order.models';
import { OrderService } from './order.service';

const detail: OrderDetail = {
  id: 'o1',
  tenantId: 't1',
  channelConnectionId: 'c1',
  channelDisplayName: 'Myntra',
  externalOrderId: null,
  internalOrderNumber: 'ORD-1',
  orderSource: 'MANUAL',
  status: 'NEW',
  orderDate: '2026-12-11T00:00:00Z',
  customerName: 'Buyer',
  customerEmail: null,
  customerPhone: null,
  shippingAddress: {
    line1: '1 Road',
    line2: null,
    city: 'Delhi',
    state: 'Delhi',
    postalCode: '110001',
    country: 'India',
  },
  billingAddress: null,
  currency: 'INR',
  subtotal: 20,
  discountAmount: 0,
  taxAmount: 0,
  shippingAmount: 0,
  totalAmount: 20,
  notes: null,
  slaDeadline: null,
  items: [
    {
      id: 'i1',
      skuId: 's1',
      warehouseId: 'w1',
      sellerSkuCode: 'TEE-M',
      productName: 'Black Tee',
      externalLineId: null,
      quantity: 2,
      unitPrice: 10,
      discount: 0,
      tax: 0,
      lineTotal: 20,
      createdAt: '2026-12-11T00:00:00Z',
    },
  ],
  reservations: [],
  createdAt: '2026-12-11T00:00:00Z',
  updatedAt: '2026-12-11T00:00:00Z',
};

describe('OrderDetailPage', () => {
  const get = vi.fn();
  const history = vi.fn();
  const confirm = vi.fn();
  const orderDetail = vi.fn();
  const confirmSpy = vi.spyOn(window, 'confirm');

  beforeEach(() => {
    get.mockReset();
    history.mockReset();
    confirm.mockReset();
    orderDetail.mockReset();
    confirmSpy.mockReset();
    confirmSpy.mockReturnValue(true);
    get.mockResolvedValue(detail);
    history.mockResolvedValue([
      {
        id: 'h1',
        previousStatus: null,
        newStatus: 'NEW',
        reason: 'Order created',
        performedByUserId: 'u1',
        createdAt: '2026-12-11T00:00:00Z',
      },
    ]);
    orderDetail.mockResolvedValue({
      order: detail,
      timeline: [
        {
          id: 'a1',
          orderId: 'o1',
          eventType: 'ORDER_CREATED',
          actorUserId: 'u1',
          metadataJson: null,
          createdAt: '2026-12-11T00:00:00Z',
        },
      ],
      openExceptions: [],
      batchId: null,
      batchNumber: null,
      fulfillmentStatus: null,
    });
  });

  async function render() {
    await TestBed.configureTestingModule({
      imports: [OrderDetailPage],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => 'o1' } } } },
        {
          provide: AuthService,
          useValue: {
            user: () => ({ role: 'OWNER' }),
            loadMe: async () => ({ role: 'OWNER' }),
            logout: async () => undefined,
          },
        },
        { provide: OrderService, useValue: { get, history, confirm, hold: vi.fn(), reopen: vi.fn(), cancel: vi.fn() } },
        { provide: OrderOpsService, useValue: { orderDetail } },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(OrderDetailPage);
    fixture.detectChanges();
    await fixture.componentInstance.ngOnInit();
    fixture.detectChanges();
    return fixture;
  }

  it('renders order number, channel, status, items and actions prominently', async () => {
    const fixture = await render();
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('ORD-1');
    expect(text).toContain('Myntra');
    expect(text).toContain('Black Tee');
    expect(text).toContain('Actions');
    expect(text).toContain('Confirm');
    expect(text).toContain('Cancel order');
    expect(text).toContain('Activity timeline');
    expect(text).toContain('ORDER_CREATED');
  });

  it('shows a single fulfillment action when fulfillable', async () => {
    get.mockResolvedValue({ ...detail, status: 'CONFIRMED' });
    orderDetail.mockResolvedValue({
      order: { ...detail, status: 'CONFIRMED' },
      timeline: [],
      openExceptions: [],
      batchId: null,
      batchNumber: null,
      fulfillmentStatus: 'CREATED',
    });
    const fixture = await render();
    const links = Array.from(fixture.nativeElement.querySelectorAll('a') as NodeListOf<HTMLAnchorElement>).map(
      (a) => a.textContent?.trim(),
    );
    const fulfillLinks = links.filter((label) => label === 'Open fulfillment');
    expect(fulfillLinks.length).toBeGreaterThanOrEqual(1);
    expect(links).not.toContain('Fulfill');
  });

  it('confirms an order', async () => {
    confirm.mockResolvedValue({ ...detail, status: 'CONFIRMED' });
    const fixture = await render();
    await fixture.componentInstance.confirm();
    expect(confirm).toHaveBeenCalledWith('o1', undefined);
    expect(fixture.componentInstance.order()?.status).toBe('CONFIRMED');
  });

  it('reports refresh failure after a successful mutation without undoing success', async () => {
    confirm.mockResolvedValue({ ...detail, status: 'CONFIRMED' });
    const fixture = await render();
    history.mockRejectedValueOnce(new Error('network'));
    orderDetail.mockRejectedValueOnce(new Error('network'));
    await fixture.componentInstance.confirm();
    fixture.detectChanges();
    expect(fixture.componentInstance.order()?.status).toBe('CONFIRMED');
    expect(fixture.componentInstance.message()).toContain('confirmed');
    expect(fixture.componentInstance.refreshWarning()).toContain('could not refresh');
    expect(fixture.componentInstance.error()).toBeNull();
  });
});
