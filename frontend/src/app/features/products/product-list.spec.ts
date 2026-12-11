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

  it('shows an empty state when there are no products', async () => {
    const fixture = await render(async () => pageOf([]));
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No products found.');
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

  it('shows an error when listing fails', async () => {
    const fixture = await render(async () => {
      throw new Error('network');
    });
    await fixture.componentInstance.load();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Could not load products');
  });
});
