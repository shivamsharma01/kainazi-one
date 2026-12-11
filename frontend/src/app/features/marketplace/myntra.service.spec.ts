import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MyntraService } from './myntra.service';

describe('MyntraService', () => {
  let service: MyntraService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(MyntraService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('omits blank secret when upserting credentials', async () => {
    const promise = service.upsertCredentials('c1', {
      merchantId: 'm1',
      secretKey: '',
      environment: 'MOCKIFY',
      baseUrl: 'http://pretrtest-neo.myntapi.com',
      mockifyBaseUrl: '',
      productionBaseUrl: '',
      productionBaseUrlConfigured: false,
      partnerStore: 'Myntra',
      mockingPartnerName: 'stage',
      callbackApiKey: '',
      inventoryAvailableMode: 'ON_HAND_MINUS_RESERVED',
      processingSlaDefault: 24,
    });
    const req = http.expectOne('/api/marketplace/myntra/connections/c1/credentials');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body.secretKey).toBeUndefined();
    expect(req.request.body.merchantId).toBe('m1');
    expect(req.request.body.mockingPartnerName).toBe('stage');
    req.flush({ id: 'c1' });
    await promise;
  });

  it('posts inventory with async flag', async () => {
    const promise = service.updateInventory(
      'c1',
      [{ sku: 'SKU1', storeCode: 'WH1', quantity: 3, processingSla: 12 }],
      true,
    );
    const req = http.expectOne('/api/marketplace/myntra/connections/c1/inventory/update');
    expect(req.request.body.async).toBe(true);
    expect(req.request.body.items[0].sku).toBe('SKU1');
    req.flush({ syncStatus: 'SUCCEEDED' });
    await promise;
  });

  it('builds seller-invoice RTD payload with tax entries', async () => {
    const promise = service.readyToDispatch(
      'c1',
      'WH1',
      [
        {
          sellerOrderId: 'SO1',
          orderLineId: 'OL1',
          invoiceNumber: 'INV-1',
          invoiceDate: '2026-01-01',
          unitTotalAmount: 100,
          taxRate: 18,
          taxType: 'GST',
          unitTaxAmount: 18,
          unitTaxableAmount: 82,
        },
      ],
      true,
    );
    const req = http.expectOne('/api/marketplace/myntra/connections/c1/orders/ready-to-dispatch');
    expect(req.request.body.orderLines[0].invoiceNumber).toBe('INV-1');
    expect(req.request.body.orderLines[0].taxEntries[0].taxType).toBe('GST');
    req.flush({ syncStatus: 'SUCCEEDED' });
    await promise;
  });

  it('never puts production simulator paths on mock order calls', async () => {
    const promise = service.mockOrder('c1', {
      endpoint: { url: 'https://seller.example/callback', headers: {}, method: 'POST' },
      processingTime: 10,
      skus: ['SKU1'],
      warehouse: 'WH1',
    });
    const req = http.expectOne('/api/marketplace/myntra/connections/c1/simulator/orders');
    expect(req.request.url).toContain('/simulator/');
    req.flush({ syncStatus: 'SUCCEEDED' });
    await promise;
  });
});
