import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter, Router } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { WarehouseFormPage } from './warehouse-form';
import { WarehouseService } from './warehouse.service';

describe('WarehouseFormPage', () => {
  const create = vi.fn();
  const update = vi.fn();

  beforeEach(() => {
    create.mockReset();
    update.mockReset();
  });

  async function render(id: string | null = null) {
    await TestBed.configureTestingModule({
      imports: [WarehouseFormPage],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => id } } } },
        {
          provide: AuthService,
          useValue: {
            user: () => ({ role: 'MEMBER' }),
            loadMe: async () => ({ role: 'MEMBER' }),
            logout: async () => undefined,
          },
        },
        {
          provide: WarehouseService,
          useValue: {
            create,
            update,
            get: async () => ({
              id,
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
            }),
          },
        },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(WarehouseFormPage);
    fixture.detectChanges();
    await fixture.componentInstance.ngOnInit();
    return fixture;
  }

  it('shows client validation before creating a warehouse', async () => {
    const fixture = await render();
    await fixture.componentInstance.submit();
    fixture.detectChanges();
    expect(fixture.componentInstance.error()).toBe('Warehouse name is required');
    expect(create).not.toHaveBeenCalled();
  });

  it('creates a warehouse and opens its details', async () => {
    create.mockResolvedValue({ id: '33333333-3333-3333-3333-333333333333' });
    const fixture = await render();
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    fixture.componentInstance.name = 'Delhi Main';
    fixture.componentInstance.code = 'DEL-MAIN';
    fixture.componentInstance.addressLine1 = '12 Industrial Road';
    fixture.componentInstance.city = 'New Delhi';
    fixture.componentInstance.state = 'Delhi';
    fixture.componentInstance.postalCode = '110001';
    fixture.componentInstance.country = 'India';
    await fixture.componentInstance.submit();
    expect(create).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalled();
  });

  it('loads and edits an existing warehouse', async () => {
    update.mockResolvedValue({ id: '11111111-1111-1111-1111-111111111111' });
    const fixture = await render('11111111-1111-1111-1111-111111111111');
    expect(fixture.componentInstance.name).toBe('Delhi Main');
    fixture.componentInstance.name = 'Delhi Primary';
    await fixture.componentInstance.submit();
    expect(update).toHaveBeenCalled();
  });

  it('shows the API error when creation fails', async () => {
    create.mockRejectedValue(new HttpErrorResponse({ status: 409, error: { error: 'That warehouse code is already used' } }));
    const fixture = await render();
    fixture.componentInstance.name = 'Delhi Main';
    fixture.componentInstance.code = 'DEL-MAIN';
    fixture.componentInstance.addressLine1 = '12 Industrial Road';
    fixture.componentInstance.city = 'New Delhi';
    fixture.componentInstance.state = 'Delhi';
    fixture.componentInstance.postalCode = '110001';
    fixture.componentInstance.country = 'India';
    await fixture.componentInstance.submit();
    expect(fixture.componentInstance.error()).toBe('That warehouse code is already used');
  });
});
