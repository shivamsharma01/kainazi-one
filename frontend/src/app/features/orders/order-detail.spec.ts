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
  const confirmSpy = vi.spyOn(window, 'confirm');

  beforeEach(() => {
    get.mockReset();
    history.mockReset();
    confirm.mockReset();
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
        {
          provide: OrderOpsService,
          useValue: {
            orderDetail: async () => ({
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
            }),
          },
        },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(OrderDetailPage);
    fixture.detectChanges();
    await fixture.componentInstance.ngOnInit();
    fixture.detectChanges();
    return fixture;
  }

  it('renders order details and history', async () => {
    const fixture = await render();
    expect(fixture.nativeElement.textContent).toContain('ORD-1');
    expect(fixture.nativeElement.textContent).toContain('Black Tee');
    expect(fixture.nativeElement.textContent).toContain('Order created');
  });

  it('confirms an order', async () => {
    confirm.mockResolvedValue({ ...detail, status: 'CONFIRMED' });
    const fixture = await render();
    await fixture.componentInstance.confirm();
    expect(confirm).toHaveBeenCalledWith('o1', undefined);
    expect(fixture.componentInstance.order()?.status).toBe('CONFIRMED');
  });
});
