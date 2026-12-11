import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ShipmentDetailPage } from './shipment-detail';
import { CourierConfig, ShipmentShipping } from './shipping.models';
import { ShippingService } from './shipping.service';

const detail: ShipmentShipping = {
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
  labels: [],
  trackingEvents: [],
};

const mockConfig: CourierConfig = {
  id: 'c1',
  providerCode: 'MOCK',
  displayName: 'Mock',
  status: 'ACTIVE',
  environment: 'TEST',
  capabilities: ['BOOK', 'LABEL', 'TRACK'],
  credentialsConfigured: false,
  createdAt: '',
  updatedAt: '',
};

describe('ShipmentDetailPage', () => {
  it('books with selected courier configuration', async () => {
    const book = vi.fn(async () => ({ ...detail, bookingStatus: 'BOOKED', providerCode: 'MOCK', trackingNumber: 'MOCK-1' }));
    await TestBed.configureTestingModule({
      imports: [ShipmentDetailPage],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => 's1' } } } },
        {
          provide: AuthService,
          useValue: {
            user: () => ({ role: 'OWNER' }),
            loadMe: async () => ({ role: 'OWNER' }),
            logout: async () => undefined,
          },
        },
        {
          provide: ShippingService,
          useValue: {
            getShipping: async () => detail,
            listCourierConfigs: async () => [mockConfig],
            book,
          },
        },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(ShipmentDetailPage);
    await fixture.componentInstance.ngOnInit();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('SHP-1');
    await fixture.componentInstance.book();
    expect(book).toHaveBeenCalledWith('s1', 'c1', 'ui-book-s1');
  });
});
