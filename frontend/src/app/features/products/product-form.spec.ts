import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ProductFormPage } from './product-form';
import { ProductService } from './product.service';

describe('ProductFormPage', () => {
  const create = vi.fn();

  beforeEach(() => {
    create.mockReset();
  });

  async function render() {
    await TestBed.configureTestingModule({
      imports: [ProductFormPage],
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: {
            user: () => ({ role: 'MEMBER' }),
            loadMe: async () => ({ role: 'MEMBER' }),
            logout: async () => undefined,
          },
        },
        { provide: ProductService, useValue: { create } },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(ProductFormPage);
    fixture.detectChanges();
    await fixture.componentInstance.ngOnInit();
    return fixture;
  }

  it('shows client validation before creating a product', async () => {
    const fixture = await render();
    await fixture.componentInstance.submit();
    fixture.detectChanges();
    expect(fixture.componentInstance.error()).toBe('Product name is required');
    expect(create).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Product name is required');
  });

  it('creates a product and opens its details', async () => {
    create.mockResolvedValue({ id: '33333333-3333-3333-3333-333333333333' });
    const fixture = await render();
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    fixture.componentInstance.name = 'Black Cotton T-shirt';
    fixture.componentInstance.brand = 'North';
    await fixture.componentInstance.submit();
    expect(create).toHaveBeenCalledWith({
      name: 'Black Cotton T-shirt',
      description: undefined,
      brand: 'North',
    });
    expect(navigate).toHaveBeenCalled();
  });

  it('shows the API error when creation fails', async () => {
    create.mockRejectedValue(new HttpErrorResponse({ status: 400, error: { error: 'name must not be blank' } }));
    const fixture = await render();
    fixture.componentInstance.name = 'Black Cotton T-shirt';
    await fixture.componentInstance.submit();
    fixture.detectChanges();
    expect(fixture.componentInstance.error()).toBe('name must not be blank');
  });
});
