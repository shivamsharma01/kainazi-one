import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { WarehouseService } from '../warehouses/warehouse.service';
import { BatchListPage } from './batch-list';
import { BatchPage } from './order.models';
import { OrderOpsService } from './order-ops.service';

function pageOf(items: BatchPage['items'], page = 0, totalPages = 1, totalItems = items.length): BatchPage {
  return { items, page, size: 20, totalItems, totalPages };
}

describe('BatchListPage', () => {
  const listBatches = vi.fn();
  const createBatch = vi.fn();

  async function render() {
    await TestBed.configureTestingModule({
      imports: [BatchListPage],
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
          provide: OrderOpsService,
          useValue: { listBatches, createBatch },
        },
        {
          provide: WarehouseService,
          useValue: {
            list: async () => ({
              items: [
                {
                  id: 'w1',
                  tenantId: 't1',
                  name: 'Delhi',
                  code: 'DEL',
                  description: null,
                  addressLine1: '1',
                  addressLine2: null,
                  city: 'Delhi',
                  state: 'Delhi',
                  postalCode: '110001',
                  country: 'IN',
                  contactPerson: null,
                  contactPhone: null,
                  status: 'ACTIVE',
                  mappingCount: 0,
                  createdAt: '2026-01-01T00:00:00Z',
                  updatedAt: '2026-01-01T00:00:00Z',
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
    const fixture = TestBed.createComponent(BatchListPage);
    fixture.detectChanges();
    await fixture.whenStable();
    return fixture;
  }

  beforeEach(() => {
    listBatches.mockReset();
    createBatch.mockReset();
    listBatches.mockResolvedValue(
      pageOf([
        {
          id: 'b1',
          batchNumber: 'BATCH-1',
          warehouseId: 'w1',
          warehouseName: 'Delhi',
          status: 'OPEN',
          createdByUserId: 'u1',
          orderCount: 2,
          createdAt: '2026-01-01T00:00:00Z',
          updatedAt: '2026-01-01T00:00:00Z',
          completedAt: null,
        },
      ]),
    );
  });

  it('renders batches and separates create warehouse from status filter', async () => {
    const fixture = await render();
    fixture.detectChanges();
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('BATCH-1');
    expect(text).toContain('Create batch');
    expect(text).toContain('Filter queue');
    expect(text).toContain('Warehouse for new batch');
  });

  it('pages through batches', async () => {
    listBatches
      .mockResolvedValueOnce(pageOf([], 0, 2, 25))
      .mockResolvedValueOnce(
        pageOf(
          [
            {
              id: 'b2',
              batchNumber: 'BATCH-2',
              warehouseId: 'w1',
              warehouseName: 'Delhi',
              status: 'OPEN',
              createdByUserId: 'u1',
              orderCount: 1,
              createdAt: '2026-01-02T00:00:00Z',
              updatedAt: '2026-01-02T00:00:00Z',
              completedAt: null,
            },
          ],
          1,
          2,
          25,
        ),
      );
    const fixture = await render();
    await fixture.componentInstance.load(1);
    fixture.detectChanges();
    expect(listBatches).toHaveBeenCalledWith('', 1, 20);
    expect(fixture.nativeElement.textContent).toContain('BATCH-2');
  });

  it('resets to page 0 when the status filter changes', async () => {
    const fixture = await render();
    listBatches.mockClear();
    fixture.componentInstance.statusFilter = 'OPEN';
    await fixture.componentInstance.applyStatusFilter();
    expect(listBatches).toHaveBeenCalledWith('OPEN', 0, 20);
  });

  it('clears stale rows after a failed reload', async () => {
    const fixture = await render();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('BATCH-1');

    listBatches.mockRejectedValueOnce(new Error('network'));
    await fixture.componentInstance.load(0);
    fixture.detectChanges();
    expect(fixture.componentInstance.page()).toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain('BATCH-1');
    expect(fixture.nativeElement.textContent).toContain('Could not load batches');
  });

  it('shows empty filter state', async () => {
    listBatches.mockResolvedValue(pageOf([]));
    const fixture = await render();
    await fixture.componentInstance.load(0);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No batches for this filter');
  });
});
