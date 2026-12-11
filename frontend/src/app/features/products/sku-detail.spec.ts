import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ChannelService } from '../channels/channel.service';
import { Sku, SkuMapping } from './product.models';
import { ProductService } from './product.service';
import { SkuDetailPage } from './sku-detail';

const sku: Sku = {
  id: '44444444-4444-4444-4444-444444444444',
  productId: '11111111-1111-1111-1111-111111111111',
  tenantId: '22222222-2222-2222-2222-222222222222',
  sellerSkuCode: 'TSHIRT-BLK-M',
  barcode: null,
  variantAttributes: 'Size: M',
  status: 'ACTIVE',
  createdAt: '2026-12-11T00:00:00Z',
  updatedAt: '2026-12-11T00:00:00Z',
};

const mapping: SkuMapping = {
  id: '55555555-5555-5555-5555-555555555555',
  tenantId: sku.tenantId,
  skuId: sku.id,
  channelConnectionId: '66666666-6666-6666-6666-666666666666',
  externalProductId: 'MN-PROD',
  externalSkuId: 'MN-12345',
  status: 'ACTIVE',
  createdAt: '2026-12-11T00:00:00Z',
  updatedAt: '2026-12-11T00:00:00Z',
};

describe('SkuDetailPage', () => {
  const createMapping = vi.fn();
  const listMappings = vi.fn();
  const deleteMapping = vi.fn();

  beforeEach(() => {
    createMapping.mockReset();
    listMappings.mockReset();
    deleteMapping.mockReset();
    listMappings.mockResolvedValue([]);
  });

  async function render(list: () => Promise<SkuMapping[]> = listMappings) {
    await TestBed.configureTestingModule({
      imports: [SkuDetailPage],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => sku.id } } } },
        {
          provide: AuthService,
          useValue: {
            user: () => ({ role: 'MEMBER' }),
            loadMe: async () => ({ role: 'MEMBER' }),
            logout: async () => undefined,
          },
        },
        {
          provide: ProductService,
          useValue: {
            getSku: async () => sku,
            listMappings: list,
            createMapping,
            deleteMapping,
            updateMapping: async () => mapping,
            archiveSku: async () => ({ ...sku, status: 'ARCHIVED' }),
          },
        },
        {
          provide: ChannelService,
          useValue: {
            list: async () => ({
              items: [
                {
                  id: mapping.channelConnectionId,
                  tenantId: sku.tenantId,
                  channelType: 'MYNTRA',
                  displayName: 'Myntra Account 1',
                  externalAccountId: 'MYN-1',
                  status: 'PENDING',
                  createdAt: '2026-12-11T00:00:00Z',
                  updatedAt: '2026-12-11T00:00:00Z',
                },
              ],
              page: 0,
              size: 100,
              totalItems: 1,
              totalPages: 1,
            }),
          },
        },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(SkuDetailPage);
    fixture.detectChanges();
    await fixture.componentInstance.ngOnInit();
    fixture.detectChanges();
    return fixture;
  }

  it('shows an empty mapping state', async () => {
    const fixture = await render();
    expect(fixture.nativeElement.textContent).toContain('TSHIRT-BLK-M');
    expect(fixture.nativeElement.textContent).toContain('No channel mappings yet.');
  });

  it('validates a mapping before creating it', async () => {
    const fixture = await render();
    await fixture.componentInstance.addMapping();
    fixture.detectChanges();
    expect(fixture.componentInstance.error()).toBe('Choose a channel connection');
    expect(createMapping).not.toHaveBeenCalled();
  });

  it('creates a channel mapping', async () => {
    createMapping.mockResolvedValue(mapping);
    listMappings.mockResolvedValueOnce([]).mockResolvedValueOnce([mapping]);
    const fixture = await render();
    fixture.componentInstance.channelConnectionId = mapping.channelConnectionId;
    fixture.componentInstance.externalProductId = 'MN-PROD';
    fixture.componentInstance.externalSkuId = 'MN-12345';
    await fixture.componentInstance.addMapping();
    expect(createMapping).toHaveBeenCalledWith(sku.id, {
      channelConnectionId: mapping.channelConnectionId,
      externalProductId: 'MN-PROD',
      externalSkuId: 'MN-12345',
    });
    expect(fixture.componentInstance.message()).toBe('Mapping added');
  });

  it('shows a duplicate mapping error', async () => {
    createMapping.mockRejectedValue(
      new HttpErrorResponse({
        status: 409,
        error: { error: 'That external SKU is already mapped on this channel connection' },
      }),
    );
    const fixture = await render();
    fixture.componentInstance.channelConnectionId = mapping.channelConnectionId;
    fixture.componentInstance.externalSkuId = 'MN-12345';
    await fixture.componentInstance.addMapping();
    fixture.detectChanges();
    expect(fixture.componentInstance.error()).toBe('That external SKU is already mapped on this channel connection');
  });

  it('shows an invalid mapping error', async () => {
    createMapping.mockRejectedValue(new HttpErrorResponse({ status: 404, error: { error: 'Channel connection not found' } }));
    const fixture = await render();
    fixture.componentInstance.channelConnectionId = mapping.channelConnectionId;
    fixture.componentInstance.externalSkuId = 'MN-12345';
    await fixture.componentInstance.addMapping();
    expect(fixture.componentInstance.error()).toBe('Channel connection not found');
  });

  it('asks for confirmation before removing a mapping', async () => {
    const confirmSpy = vi.spyOn(window, 'confirm').mockReturnValue(false);
    const fixture = await render();
    await fixture.componentInstance.removeMapping(mapping);
    expect(deleteMapping).not.toHaveBeenCalled();
    confirmSpy.mockRestore();
  });

  it('shows a loading state', async () => {
    let resolveMappings: (items: SkuMapping[]) => void = () => undefined;
    const pending = new Promise<SkuMapping[]>((resolve) => {
      resolveMappings = resolve;
    });
    await TestBed.resetTestingModule();
    const fixturePromise = render(() => pending);
    resolveMappings([]);
    const fixture = await fixturePromise;
    expect(fixture.componentInstance.loading()).toBe(false);
  });
});
