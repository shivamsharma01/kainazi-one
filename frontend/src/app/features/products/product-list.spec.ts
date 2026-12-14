import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ProductListPage } from './product-list';
import { Product, ProductPage } from './product.models';
import { ProductService } from './product.service';

const product: Product = {
  id: '11111111-1111-1111-1111-111111111111',
  tenantId: '22222222-2222-2222-2222-222222222222',
  name: 'Black Cotton T-shirt',
  description: null,
  brand: 'North',
  status: 'ACTIVE',
  createdAt: '2026-12-11T00:00:00Z',
  updatedAt: '2026-12-11T00:00:00Z',
};

function pageOf(items: Product[]): ProductPage {
  return { items, page: 0, size: 20, totalItems: items.length, totalPages: items.length ? 1 : 0 };
}

describe('ProductListPage', () => {
  async function render(list: ProductService['list']) {
    await TestBed.configureTestingModule({
      imports: [ProductListPage],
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
          provide: ProductService,
          useValue: {
            list,
            searchSkus: async () => ({ items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 }),
          },
        },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(ProductListPage);
    fixture.detectChanges();
    return fixture;
  }

  it('shows a loading state before products arrive', async () => {
    let resolveList: (page: ProductPage) => void = () => undefined;
    const fixture = await render(
      () =>
        new Promise<ProductPage>((resolve) => {
          resolveList = resolve;
        }),
    );
    expect(fixture.nativeElement.textContent).toContain('Loading products');
    resolveList(pageOf([]));
    await fixture.whenStable();
    fixture.detectChanges();
  });

  it('shows an empty catalog state when there are no products', async () => {
    const fixture = await render(async () => pageOf([]));
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No products yet.');
  });

  it('shows a filtered-empty state after a successful search with no matches', async () => {
    const fixture = await render(async () => pageOf([]));
    fixture.componentInstance.query = 'NoSuchProduct';
    await fixture.componentInstance.search();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No products match this search.');
    expect(fixture.nativeElement.textContent).not.toContain('Create your first product');
  });

  it('renders products and their status', async () => {
    const fixture = await render(async () => pageOf([product]));
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Black Cotton T-shirt');
    expect(fixture.nativeElement.textContent).toContain('ACTIVE');
    expect(fixture.nativeElement.textContent).toContain('Create product');
  });

  it('searches products by name', async () => {
    const list = vi.fn(async () => pageOf([product]));
    const fixture = await render(list);
    await fixture.componentInstance.load();
    fixture.componentInstance.query = 'Black';
    await fixture.componentInstance.search();
    expect(list).toHaveBeenCalledWith('Black', 0, 20);
  });

  it('shows an error on initial load failure', async () => {
    const fixture = await render(async () => {
      throw new Error('network');
    });
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Could not load products');
    expect(fixture.nativeElement.textContent).toContain('Retry');
    expect(fixture.componentInstance.page()).toBeNull();
  });

  it('does not present stale products after a failed reload', async () => {
    let failNext = false;
    const list = vi.fn(async () => {
      if (failNext) {
        throw new Error('network');
      }
      return pageOf([product]);
    });
    const fixture = await render(list);
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Black Cotton T-shirt');

    failNext = true;
    fixture.componentInstance.query = 'Black';
    await fixture.componentInstance.search();
    fixture.detectChanges();
    expect(fixture.componentInstance.page()).toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain('Black Cotton T-shirt');
    expect(fixture.nativeElement.textContent).toContain('Could not load products');
  });

  it('retries after a failed load', async () => {
    let failNext = true;
    const list = vi.fn(async () => {
      if (failNext) {
        throw new Error('network');
      }
      return pageOf([product]);
    });
    const fixture = await render(list);
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.componentInstance.page()).toBeNull();

    failNext = false;
    await fixture.componentInstance.retry();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Black Cotton T-shirt');
  });
});
