import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { WarehouseListPage } from './warehouse-list';
import { Warehouse, WarehousePage } from './warehouse.models';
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
  mappingCount: 2,
  createdAt: '2026-12-11T00:00:00Z',
  updatedAt: '2026-12-11T00:00:00Z',
};

function pageOf(items: Warehouse[]): WarehousePage {
  return { items, page: 0, size: 20, totalItems: items.length, totalPages: items.length ? 1 : 0 };
}

describe('WarehouseListPage', () => {
  async function render(list: WarehouseService['list']) {
    await TestBed.configureTestingModule({
      imports: [WarehouseListPage],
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
        { provide: WarehouseService, useValue: { list } },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(WarehouseListPage);
    fixture.detectChanges();
    return fixture;
  }

  it('shows a loading state before warehouses arrive', async () => {
    let resolveList: (page: WarehousePage) => void = () => undefined;
    const fixture = await render(
      () =>
        new Promise<WarehousePage>((resolve) => {
          resolveList = resolve;
        }),
    );
    expect(fixture.nativeElement.textContent).toContain('Loading warehouses');
    resolveList(pageOf([]));
    await fixture.whenStable();
  });

  it('shows an empty catalog state when there are no warehouses', async () => {
    const fixture = await render(async () => pageOf([]));
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No warehouses yet.');
  });

  it('shows a filtered-empty state after filters with no matches', async () => {
    const fixture = await render(async () => pageOf([]));
    fixture.componentInstance.query = 'Nowhere';
    fixture.componentInstance.statusFilter = 'INACTIVE';
    await fixture.componentInstance.search();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No warehouses match these filters.');
  });

  it('renders warehouses with mapping counts', async () => {
    const fixture = await render(async () => pageOf([warehouse]));
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Delhi Main');
    expect(fixture.nativeElement.textContent).toContain('DEL-MAIN');
    expect(fixture.nativeElement.textContent).toContain('New Delhi, Delhi');
    expect(fixture.nativeElement.textContent).toContain('2');
  });

  it('searches and filters warehouses', async () => {
    const list = vi.fn(async () => pageOf([warehouse]));
    const fixture = await render(list);
    await fixture.componentInstance.load();
    fixture.componentInstance.query = 'Delhi';
    fixture.componentInstance.statusFilter = 'ACTIVE';
    await fixture.componentInstance.search();
    expect(list).toHaveBeenCalledWith('Delhi', 'ACTIVE', 0, 20);
  });

  it('shows an error on initial load failure', async () => {
    const fixture = await render(async () => {
      throw new Error('network');
    });
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Could not load warehouses');
    expect(fixture.nativeElement.textContent).toContain('Retry');
    expect(fixture.componentInstance.page()).toBeNull();
  });

  it('does not present stale warehouses after a failed reload', async () => {
    let failNext = false;
    const list = vi.fn(async () => {
      if (failNext) {
        throw new Error('network');
      }
      return pageOf([warehouse]);
    });
    const fixture = await render(list);
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Delhi Main');

    failNext = true;
    fixture.componentInstance.statusFilter = 'INACTIVE';
    await fixture.componentInstance.search();
    fixture.detectChanges();
    expect(fixture.componentInstance.page()).toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain('Delhi Main');
    expect(fixture.nativeElement.textContent).toContain('Could not load warehouses');
  });

  it('retries after a failed load', async () => {
    let failNext = true;
    const list = vi.fn(async () => {
      if (failNext) {
        throw new Error('network');
      }
      return pageOf([warehouse]);
    });
    const fixture = await render(list);
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.componentInstance.page()).toBeNull();

    failNext = false;
    await fixture.componentInstance.retry();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Delhi Main');
  });
});
