import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ChannelService } from '../channels/channel.service';
import { WarehouseDetailPage } from './warehouse-detail';
import { Warehouse, WarehouseMapping } from './warehouse.models';
import { WarehouseService } from './warehouse.service';

const warehouse: Warehouse = {
  id: '11111111-1111-1111-1111-111111111111',
  tenantId: '22222222-2222-2222-2222-222222222222',
  name: 'Delhi Main',
  code: 'DEL-MAIN',
  description: null,
  addressLine1: '12 Industrial Road',
  addressLine2: null,
  city: 'New Delhi',
  state: 'Delhi',
  postalCode: '110001',
  country: 'India',
  contactPerson: null,
  contactPhone: null,
  status: 'ACTIVE',
  mappingCount: 0,
  createdAt: '2026-12-11T00:00:00Z',
  updatedAt: '2026-12-11T00:00:00Z',
};

const mapping: WarehouseMapping = {
  id: '55555555-5555-5555-5555-555555555555',
  tenantId: warehouse.tenantId,
  warehouseId: warehouse.id,
  channelConnectionId: '66666666-6666-6666-6666-666666666666',
  externalWarehouseId: 'MN-DEL-001',
  externalWarehouseName: 'Myntra Delhi',
  status: 'ACTIVE',
  createdAt: '2026-12-11T00:00:00Z',
  updatedAt: '2026-12-11T00:00:00Z',
};

describe('WarehouseDetailPage', () => {
  const createMapping = vi.fn();
  const updateMapping = vi.fn();
  const deleteMapping = vi.fn();
  const updateStatus = vi.fn();
  const listMappings = vi.fn();

  beforeEach(() => {
    createMapping.mockReset();
    updateMapping.mockReset();
    deleteMapping.mockReset();
    updateStatus.mockReset();
    listMappings.mockReset();
    listMappings.mockResolvedValue([]);
  });

  async function render(list: () => Promise<WarehouseMapping[]> = listMappings) {
    await TestBed.configureTestingModule({
      imports: [WarehouseDetailPage],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => warehouse.id } } } },
        {
          provide: AuthService,
          useValue: {
            user: () => ({ role: 'OWNER' }),
            loadMe: async () => ({ role: 'OWNER' }),
            logout: async () => undefined,
          },
        },
        {
          provide: WarehouseService,
          useValue: {
            get: async () => warehouse,
            listMappings: list,
            createMapping,
            updateMapping,
            deleteMapping,
            updateStatus,
          },
        },
        {
          provide: ChannelService,
          useValue: {
            list: async () => ({
              items: [
                {
                  id: mapping.channelConnectionId,
                  tenantId: warehouse.tenantId,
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
    const fixture = TestBed.createComponent(WarehouseDetailPage);
    fixture.detectChanges();
    await fixture.componentInstance.ngOnInit();
    fixture.detectChanges();
    return fixture;
  }

  it('shows warehouse details and an empty mapping state', async () => {
    const fixture = await render();
    expect(fixture.nativeElement.textContent).toContain('Delhi Main');
    expect(fixture.nativeElement.textContent).toContain('No channel warehouse mappings yet.');
  });

  it('validates a mapping before creating it', async () => {
    const fixture = await render();
    await fixture.componentInstance.addMapping();
    expect(fixture.componentInstance.error()).toBe('Choose a channel connection');
    expect(createMapping).not.toHaveBeenCalled();
  });

  it('creates a channel warehouse mapping', async () => {
    createMapping.mockResolvedValue(mapping);
    listMappings.mockResolvedValueOnce([]).mockResolvedValueOnce([mapping]);
    const fixture = await render();
    fixture.componentInstance.channelConnectionId = mapping.channelConnectionId;
    fixture.componentInstance.externalWarehouseId = 'MN-DEL-001';
    fixture.componentInstance.externalWarehouseName = 'Myntra Delhi';
    await fixture.componentInstance.addMapping();
    expect(createMapping).toHaveBeenCalledWith(warehouse.id, {
      channelConnectionId: mapping.channelConnectionId,
      externalWarehouseId: 'MN-DEL-001',
      externalWarehouseName: 'Myntra Delhi',
    });
    expect(fixture.componentInstance.message()).toBe('Mapping added');
  });

  it('edits a mapping', async () => {
    updateMapping.mockResolvedValue({ ...mapping, status: 'INACTIVE' });
    listMappings.mockResolvedValue([mapping]);
    const fixture = await render();
    fixture.componentInstance.startEdit(mapping);
    fixture.componentInstance.editStatus = 'INACTIVE';
    await fixture.componentInstance.saveMapping();
    expect(updateMapping).toHaveBeenCalledWith(mapping.id, {
      externalWarehouseId: 'MN-DEL-001',
      externalWarehouseName: 'Myntra Delhi',
      status: 'INACTIVE',
    });
    expect(fixture.componentInstance.message()).toBe('Mapping updated');
  });

  it('shows a duplicate mapping error', async () => {
    createMapping.mockRejectedValue(
      new HttpErrorResponse({
        status: 409,
        error: { error: 'That external warehouse is already mapped on this channel connection' },
      }),
    );
    const fixture = await render();
    fixture.componentInstance.channelConnectionId = mapping.channelConnectionId;
    fixture.componentInstance.externalWarehouseId = 'MN-DEL-001';
    await fixture.componentInstance.addMapping();
    expect(fixture.componentInstance.error()).toBe(
      'That external warehouse is already mapped on this channel connection',
    );
  });

  it('asks for confirmation before status changes and mapping removal', async () => {
    const confirmSpy = vi.spyOn(window, 'confirm').mockReturnValue(false);
    const fixture = await render();
    await fixture.componentInstance.setStatus('INACTIVE');
    await fixture.componentInstance.removeMapping(mapping);
    expect(updateStatus).not.toHaveBeenCalled();
    expect(deleteMapping).not.toHaveBeenCalled();
    confirmSpy.mockRestore();
  });

  it('deactivates a warehouse after confirmation', async () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    updateStatus.mockResolvedValue({ ...warehouse, status: 'INACTIVE' });
    const fixture = await render();
    await fixture.componentInstance.setStatus('INACTIVE');
    expect(updateStatus).toHaveBeenCalledWith(warehouse.id, 'INACTIVE');
    expect(fixture.componentInstance.message()).toBe('Warehouse deactivated');
    vi.restoreAllMocks();
  });
});
