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
  trackingNumber: 'AWB-99',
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
  });

  it('searches by AWB and booking status via backend filters', async () => {
    const listShipments = vi.fn(async () => pageOf([summary]));
    const fixture = await render(listShipments);
    fixture.componentInstance.q = 'AWB-99';
    fixture.componentInstance.bookingStatus = 'NOT_BOOKED';
    await fixture.componentInstance.search();
    expect(listShipments).toHaveBeenCalledWith(0, 20, {
      q: 'AWB-99',
      bookingStatus: 'NOT_BOOKED',
    });
  });

  it('clears results on failed search', async () => {
    let fail = false;
    const listShipments = vi.fn(async () => {
      if (fail) {
        throw new Error('network');
      }
      return pageOf([summary]);
    });
    const fixture = await render(listShipments);
    expect(fixture.nativeElement.textContent).toContain('SHP-1');
    fail = true;
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.componentInstance.page()).toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain('SHP-1');
  });
});
