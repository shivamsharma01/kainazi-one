import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ShipmentListPage } from './shipment-list';
import { ShipmentPage, ShipmentSummary } from './shipping.models';
import { ShippingService } from './shipping.service';

const summary: ShipmentSummary = {
  id: 's1',
  fulfillmentId: 'f1',
  packageId: 'p1',
  shipmentReference: 'SHP-1',
  carrierName: null,
  trackingNumber: null,
  status: 'DISPATCHED',
  bookingStatus: 'NOT_BOOKED',
  courierConfigId: null,
  providerCode: null,
  providerBookingReference: null,
  bookedAt: null,
  bookingError: null,
  dispatchedAt: '',
  createdAt: '',
  updatedAt: '',
};

function pageOf(items: ShipmentSummary[]): ShipmentPage {
  return { items, page: 0, size: 20, totalItems: items.length, totalPages: items.length ? 1 : 0 };
}

describe('ShipmentListPage', () => {
  async function render(listShipments: ShippingService['listShipments']) {
    await TestBed.configureTestingModule({
      imports: [ShipmentListPage],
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
        { provide: ShippingService, useValue: { listShipments } },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(ShipmentListPage);
    fixture.detectChanges();
    await fixture.componentInstance.load();
    fixture.detectChanges();
    return fixture;
  }

  it('lists shipments with manage link and courier configs entry', async () => {
    const fixture = await render(vi.fn(async () => pageOf([summary])));
    const el: HTMLElement = fixture.nativeElement;
    expect(el.textContent).toContain('SHP-1');
    expect(el.querySelector('a[href="/shipping/s1"]')).toBeTruthy();
    expect(el.querySelector('a[href="/shipping/couriers"]')).toBeTruthy();
    expect(el.querySelector('nav a[href="/shipping"]')).toBeTruthy();
  });
});
