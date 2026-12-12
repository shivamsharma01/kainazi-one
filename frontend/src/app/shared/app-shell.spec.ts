import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { AppShell } from './app-shell';

describe('AppShell', () => {
  it('renders Work Catalog and Network groups for authenticated users', async () => {
    await TestBed.configureTestingModule({
      imports: [AppShell],
      providers: [
        provideRouter([{ path: '**', children: [] }]),
        {
          provide: AuthService,
          useValue: {
            user: () => ({
              displayName: 'Ada',
              email: 'ada@example.com',
              tenantName: 'Acme',
              role: 'OWNER',
            }),
            loadMe: async () => undefined,
            logout: async () => undefined,
          },
        },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(AppShell);
    fixture.detectChanges();
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Kainazi One');
    expect(text).toContain('Work');
    expect(text).toContain('Orders');
    expect(text).toContain('Catalog');
    expect(text).toContain('Products');
    expect(text).toContain('Network');
    expect(text).toContain('Marketplace');
    expect(text).toContain('Ada');
    expect(text).toContain('Acme');
    expect(text).toContain('Sign out');
  });

  it('marks Orders active for order detail paths', async () => {
    await TestBed.configureTestingModule({
      imports: [AppShell],
      providers: [
        provideRouter([{ path: '**', children: [] }]),
        {
          provide: AuthService,
          useValue: {
            user: () => ({ displayName: 'Ada', email: 'a@e.com', tenantName: 'Acme', role: 'OWNER' }),
            loadMe: async () => undefined,
            logout: async () => undefined,
          },
        },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(AppShell);
    const shell = fixture.componentInstance;
    shell.path.set('/orders/abc');
    expect(shell.isActive({ label: 'Orders', path: '/orders' })).toBe(true);
    expect(shell.isActive({ label: 'Batches', path: '/order-ops/batches' })).toBe(false);
  });

  it('signs out and navigates to login', async () => {
    const logout = vi.fn(async () => undefined);
    await TestBed.configureTestingModule({
      imports: [AppShell],
      providers: [
        provideRouter([{ path: 'login', children: [] }]),
        {
          provide: AuthService,
          useValue: {
            user: () => null,
            loadMe: async () => undefined,
            logout,
          },
        },
      ],
    }).compileComponents();

    const fixture = TestBed.createComponent(AppShell);
    const router = TestBed.inject(Router);
    const navigateSpy = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    await fixture.componentInstance.logout();
    expect(logout).toHaveBeenCalled();
    expect(navigateSpy).toHaveBeenCalledWith('/login');
  });
});
