import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ChannelService } from '../channels/channel.service';
import { MarketplaceService } from './marketplace.service';
import { MyntraDetailPage } from './myntra-detail';
import { MyntraService } from './myntra.service';

const connection = {
  id: 'c1',
  tenantId: 't1',
  channelType: 'MYNTRA' as const,
  displayName: 'Myntra Mockify',
  externalAccountId: 'merchant-1',
  status: 'ACTIVE' as const,
  authType: 'TOKEN' as const,
  authStatus: 'HEALTHY' as const,
  credentialsConfigured: true,
  tokenExpiresAt: '2026-12-31T00:00:00Z',
  lastAuthAt: null,
  lastSyncAt: null,
  syncHealth: 'HEALTHY' as const,
  integrationVersion: 'ppmp-v4',
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
};

const maskedMockify = {
  merchantId: 'merchant-1',
  secretKeyConfigured: true,
  secretKeyMasked: '****ab',
  environment: 'MOCKIFY' as const,
  baseUrl: 'http://pretrtest-neo.myntapi.com',
  mockifyBaseUrl: null,
  productionBaseUrl: null,
  productionBaseUrlConfigured: false,
  partnerStore: 'Myntra',
  mockingPartnerName: 'partner-test',
  accessTokenPresent: true,
  refreshTokenPresent: true,
  tokenExpiresAt: '2026-12-31T00:00:00Z',
  callbackApiKeyConfigured: true,
  inventoryAvailableMode: 'ON_HAND_MINUS_RESERVED' as const,
  processingSlaDefault: 24,
};

function emptyPage() {
  return { items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 };
}

describe('MyntraDetailPage', () => {
  async function setup(options?: {
    environment?: 'MOCKIFY' | 'PRODUCTION';
    role?: string;
  }) {
    const environment = options?.environment ?? 'MOCKIFY';
    const role = options?.role ?? 'OWNER';
    const myntra = {
      getCredentials: async () => ({ ...maskedMockify, environment }),
      integrationStatus: async () => ({
        credentialsConfigured: true,
        environment,
        production: environment === 'PRODUCTION',
      }),
      downloadDocumentContent: vi.fn(async () => new Blob(['doc'])),
      upsertCredentials: vi.fn(async () => connection),
      generateToken: vi.fn(async () => connection),
      refreshToken: vi.fn(async () => ({
        syncOperationId: 's1',
        syncStatus: 'SUCCEEDED',
        httpStatus: 200,
        body: {},
        rawText: '{}',
        notes: [],
      })),
      updateInventory: vi.fn(async () => ({
        syncOperationId: 's2',
        syncStatus: 'SUCCEEDED',
        httpStatus: 200,
        body: {},
        rawText: '[]',
        notes: [],
      })),
      searchInventory: vi.fn(),
      upsertSkus: vi.fn(),
      upsertWarehouses: vi.fn(),
      getOrder: vi.fn(),
      readyToDispatch: vi.fn(),
      readyToShip: vi.fn(),
      cancelItems: vi.fn(),
      linkOrder: vi.fn(),
      listLinks: async () => [
        {
          id: 'l1',
          channelConnectionId: 'c1',
          orderId: 'o1',
          sellerOrderId: 'SO-1',
          createdAt: '2026-01-02T00:00:00Z',
        },
      ],
      registerPacket: vi.fn(),
      listPackets: async () => [
        {
          id: 'p1',
          channelConnectionId: 'c1',
          orderId: 'o1',
          packetId: 'PKT-1',
          trackingNumber: 'TRK-1',
          status: 'RTD',
          rawSummary: null,
          updatedAt: '2026-01-02T00:00:00Z',
        },
      ],
      getPacket: vi.fn(),
      fetchInvoice: vi.fn(),
      fetchShippingLabel: vi.fn(),
      listDocuments: vi.fn(),
      mockOrder: vi.fn(async () => ({
        syncOperationId: 's3',
        syncStatus: 'SUCCEEDED',
        httpStatus: 200,
        body: { sellerOrderId: 'SO-99' },
        rawText: '{"sellerOrderId":"SO-99"}',
        notes: [],
      })),
      simulatePacket: vi.fn(),
      simulateOrderLines: vi.fn(),
      simulateUnhold: vi.fn(),
      simulateRto: vi.fn(),
      simulateRtoUpdate: vi.fn(),
      simulateRtv: vi.fn(),
      simulateRtvUpdate: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [MyntraDetailPage],
      providers: [
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: { get: () => 'c1' } } },
        },
        {
          provide: AuthService,
          useValue: {
            user: () => ({ role }),
            loadMe: async () => ({ role }),
            logout: async () => undefined,
          },
        },
        {
          provide: ChannelService,
          useValue: { get: async () => connection },
        },
        {
          provide: MarketplaceService,
          useValue: {
            listSync: async () => ({
              items: [
                {
                  id: 's1',
                  channelConnectionId: 'c1',
                  marketplaceCode: 'MYNTRA',
                  operationType: 'INVENTORY_PUSH',
                  direction: 'OUTBOUND',
                  status: 'SUCCEEDED',
                  correlationId: 'x',
                  idempotencyKey: 'y',
                  attemptCount: 1,
                  startedAt: null,
                  completedAt: '2026-01-03T00:00:00Z',
                  lastErrorCode: null,
                  lastErrorMessage: null,
                  resultSummary: 'ok',
                  createdAt: '2026-01-03T00:00:00Z',
                  updatedAt: '2026-01-03T00:00:00Z',
                },
              ],
              page: 0,
              size: 20,
              totalItems: 1,
              totalPages: 1,
            }),
            listEvents: async () => emptyPage(),
          },
        },
        { provide: MyntraService, useValue: myntra },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(MyntraDetailPage);
    await fixture.componentInstance.load();
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, myntra, page: fixture.componentInstance };
  }

  it('shows masked credentials and environment on the dashboard', async () => {
    const { fixture, page } = await setup();
    page.setTab('config');
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.textContent).toContain('****ab');
    expect(el.textContent).toContain('MOCKIFY');
    expect(el.querySelector('input[name="secretKey"]')?.getAttribute('type')).toBe('password');
  });

  it('saves credentials and generates tokens for OWNER', async () => {
    const { page, myntra } = await setup();
    page.form.merchantId = 'merchant-1';
    page.form.secretKey = 'new-secret';
    await page.saveCredentials();
    expect(myntra.upsertCredentials).toHaveBeenCalled();
    await page.generateToken();
    expect(myntra.generateToken).toHaveBeenCalledWith('c1');
  });

  it('submits inventory updates', async () => {
    const { page, myntra } = await setup();
    page.inventoryItems = [{ sku: 'SKU1', storeCode: 'WH1', quantity: 5, processingSla: 24 }];
    await page.submitInventory();
    expect(myntra.updateInventory).toHaveBeenCalled();
  });

  it('preserves multiple complete RTD lines and ignores blank rows only', async () => {
    const { page, myntra } = await setup();
    myntra.readyToDispatch.mockResolvedValue({
      syncOperationId: 's-rtd',
      syncStatus: 'SUCCEEDED',
      httpStatus: 200,
      body: {},
      rawText: '{}',
      notes: [],
    });
    page.rtdWarehouse = 'WH1';
    page.rtdLines = [
      {
        sellerOrderId: 'SO-1',
        orderLineId: 'L1',
        invoiceNumber: '',
        invoiceDate: '',
        unitTotalAmount: null,
        taxRate: null,
        taxType: 'GST',
        unitTaxAmount: null,
        unitTaxableAmount: null,
      },
      {
        sellerOrderId: 'SO-1',
        orderLineId: 'L2',
        invoiceNumber: '',
        invoiceDate: '',
        unitTotalAmount: null,
        taxRate: null,
        taxType: 'GST',
        unitTaxAmount: null,
        unitTaxableAmount: null,
      },
      page.emptyRtdLine(),
    ];
    await page.submitRtd();
    expect(myntra.readyToDispatch).toHaveBeenCalledWith(
      'c1',
      'WH1',
      expect.arrayContaining([
        expect.objectContaining({ orderLineId: 'L1' }),
        expect.objectContaining({ orderLineId: 'L2' }),
      ]),
      false,
    );
    expect(myntra.readyToDispatch.mock.calls[0][2]).toHaveLength(2);
    expect(page.message()).toContain('2 line');
  });

  it('blocks submit when a second RTD line is only partially filled', async () => {
    const { page, myntra } = await setup();
    page.rtdWarehouse = 'WH1';
    page.rtdLines = [
      {
        sellerOrderId: 'SO-1',
        orderLineId: 'L1',
        invoiceNumber: '',
        invoiceDate: '',
        unitTotalAmount: null,
        taxRate: null,
        taxType: 'GST',
        unitTaxAmount: null,
        unitTaxableAmount: null,
      },
      {
        sellerOrderId: 'SO-2',
        orderLineId: '',
        invoiceNumber: '',
        invoiceDate: '',
        unitTotalAmount: null,
        taxRate: null,
        taxType: 'GST',
        unitTaxAmount: null,
        unitTaxableAmount: null,
      },
    ];
    await page.submitRtd();
    expect(myntra.readyToDispatch).not.toHaveBeenCalled();
    expect(page.error()).toContain('incomplete');
  });

  it('does not show success when RTD booking fails', async () => {
    const { page, myntra } = await setup();
    myntra.readyToDispatch.mockRejectedValue(new Error('RTD rejected'));
    page.rtdWarehouse = 'WH1';
    page.rtdLines = [
      {
        sellerOrderId: 'SO-1',
        orderLineId: 'L1',
        invoiceNumber: '',
        invoiceDate: '',
        unitTotalAmount: null,
        taxRate: null,
        taxType: 'GST',
        unitTaxAmount: null,
        unitTaxableAmount: null,
      },
    ];
    await page.submitRtd();
    expect(page.message()).toBeNull();
    expect(page.error()).toBeTruthy();
  });

  it('exposes Mockify console only for MOCKIFY environment', async () => {
    const mockify = await setup({ environment: 'MOCKIFY' });
    mockify.fixture.detectChanges();
    expect(mockify.fixture.nativeElement.textContent).toContain('Mockify testing');

    TestBed.resetTestingModule();
    const production = await setup({ environment: 'PRODUCTION' });
    production.page.setTab('simulator');
    production.fixture.detectChanges();
    expect(production.fixture.nativeElement.textContent).not.toContain('Create mock order');
    production.page.mockSkus = 'SKU1';
    production.page.mockWarehouse = 'WH1';
    await production.page.createMockOrder();
    expect(production.page.error()).toContain('PRODUCTION');
    expect(production.myntra.mockOrder).not.toHaveBeenCalled();
  });

  it('shows order links and packet refs', async () => {
    const { fixture, page } = await setup();
    page.setTab('orders');
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.textContent).toContain('SO-1');
    expect(el.textContent).toContain('PKT-1');
  });

  it('hides credential editing for non-owners', async () => {
    const { fixture, page } = await setup({ role: 'MEMBER' });
    page.setTab('config');
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Only OWNER can view or edit');
  });
});
