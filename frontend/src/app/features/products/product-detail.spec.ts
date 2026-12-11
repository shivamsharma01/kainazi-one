import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ProductDetailPage } from './product-detail';
import { Product, Sku } from './product.models';
import { ProductService } from './product.service';

const product: Product = {
  id: '11111111-1111-1111-1111-111111111111',
  tenantId: '22222222-2222-2222-2222-222222222222',
  name: 'Black Cotton T-shirt',
  description: 'Soft cotton',
  brand: 'North',
  status: 'ACTIVE',
  createdAt: '2026-12-11T00:00:00Z',
  updatedAt: '2026-12-11T00:00:00Z',
};

const sku: Sku = {
  id: '44444444-4444-4444-4444-444444444444',
  productId: product.id,
  tenantId: product.tenantId,
  sellerSkuCode: 'TSHIRT-BLK-M',
  barcode: null,
  variantAttributes: 'Size: M',
  status: 'ACTIVE',
  createdAt: '2026-12-11T00:00:00Z',
  updatedAt: '2026-12-11T00:00:00Z',
};

describe('ProductDetailPage', () => {
  const createSku = vi.fn();
  const updateSku = vi.fn();
  const archiveSku = vi.fn();
  const archive = vi.fn();
  const listSkus = vi.fn();

  beforeEach(() => {
    createSku.mockReset();
    updateSku.mockReset();
    archiveSku.mockReset();
    archive.mockReset();
    listSkus.mockReset();
    listSkus.mockResolvedValue([sku]);
  });

  async function render() {
    await TestBed.configureTestingModule({
      imports: [ProductDetailPage],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => product.id } } } },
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
            get: async () => product,
            listSkus,
            createSku,
            updateSku,
            archiveSku,
            archive,
            update: async () => product,
          },
        },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(ProductDetailPage);
    fixture.detectChanges();
    await fixture.componentInstance.ngOnInit();
    fixture.detectChanges();
    return fixture;
  }

  it('shows product details and SKUs', async () => {
    const fixture = await render();
    expect(fixture.nativeElement.textContent).toContain('Black Cotton T-shirt');
    expect(fixture.nativeElement.textContent).toContain('TSHIRT-BLK-M');
  });

  it('validates a new SKU before creating it', async () => {
    const fixture = await render();
    await fixture.componentInstance.addSku();
    fixture.detectChanges();
    expect(fixture.componentInstance.error()).toBe('Seller SKU code is required');
    expect(createSku).not.toHaveBeenCalled();
  });

  it('creates a SKU', async () => {
    createSku.mockResolvedValue(sku);
    const fixture = await render();
    fixture.componentInstance.sellerSkuCode = 'TSHIRT-BLK-S';
    fixture.componentInstance.variantAttributes = 'Size: S';
    await fixture.componentInstance.addSku();
    expect(createSku).toHaveBeenCalledWith(product.id, {
      sellerSkuCode: 'TSHIRT-BLK-S',
      barcode: undefined,
      variantAttributes: 'Size: S',
    });
    expect(fixture.componentInstance.message()).toBe('SKU added');
  });

  it('edits a SKU', async () => {
    updateSku.mockResolvedValue({ ...sku, barcode: '8901' });
    const fixture = await render();
    fixture.componentInstance.startEdit(sku);
    fixture.componentInstance.editBarcode = '8901';
    await fixture.componentInstance.saveSku();
    expect(updateSku).toHaveBeenCalledWith(sku.id, {
      sellerSkuCode: 'TSHIRT-BLK-M',
      barcode: '8901',
      variantAttributes: 'Size: M',
    });
    expect(fixture.componentInstance.message()).toBe('SKU updated');
  });

  it('shows a duplicate SKU error', async () => {
    createSku.mockRejectedValue(new HttpErrorResponse({ status: 409, error: { error: 'That seller SKU code is already used' } }));
    const fixture = await render();
    fixture.componentInstance.sellerSkuCode = 'TSHIRT-BLK-M';
    await fixture.componentInstance.addSku();
    fixture.detectChanges();
    expect(fixture.componentInstance.error()).toBe('That seller SKU code is already used');
  });

  it('asks for confirmation before archiving a product', async () => {
    const confirmSpy = vi.spyOn(window, 'confirm').mockReturnValue(false);
    const fixture = await render();
    await fixture.componentInstance.archiveProduct();
    expect(confirmSpy).toHaveBeenCalled();
    expect(archive).not.toHaveBeenCalled();
    confirmSpy.mockRestore();
  });

  it('archives a product after confirmation', async () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    archive.mockResolvedValue({ ...product, status: 'ARCHIVED' });
    const fixture = await render();
    await fixture.componentInstance.archiveProduct();
    expect(archive).toHaveBeenCalledWith(product.id);
    expect(fixture.componentInstance.message()).toBe('Product archived');
    vi.restoreAllMocks();
  });

  it('asks for confirmation before archiving a SKU', async () => {
    const confirmSpy = vi.spyOn(window, 'confirm').mockReturnValue(false);
    const fixture = await render();
    await fixture.componentInstance.archiveSku(sku);
    expect(archiveSku).not.toHaveBeenCalled();
    confirmSpy.mockRestore();
  });
});
