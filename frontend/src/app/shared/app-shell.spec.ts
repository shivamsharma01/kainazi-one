import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { AppShell } from './app-shell';

describe('AppShell', () => {
  async function render() {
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
    fixture.componentInstance.ngOnInit();
    fixture.detectChanges();
    return fixture;
  }

  function revealMobileChrome(root: HTMLElement): void {
    const topbar = root.querySelector('.shell-topbar') as HTMLElement | null;
    const close = root.querySelector('.nav-close') as HTMLElement | null;
    const sidebar = root.querySelector('.sidebar') as HTMLElement | null;
    const drawerSignOut = root.querySelector('.sign-out-drawer') as HTMLElement | null;
    if (topbar) {
      topbar.style.display = 'flex';
    }
    if (close) {
      close.style.display = 'inline-flex';
    }
    if (drawerSignOut) {
      drawerSignOut.style.display = 'inline-flex';
    }
    if (sidebar) {
      sidebar.style.visibility = 'visible';
      sidebar.style.pointerEvents = 'auto';
      sidebar.style.transform = 'none';
    }
  }

  it('renders Work Catalog and Network groups for authenticated users', async () => {
    const fixture = await render();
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
    expect(fixture.nativeElement.querySelector('.skip-link')?.textContent).toContain('Skip to main content');
    expect(fixture.nativeElement.querySelector('#main-content')).toBeTruthy();
  });

  it('marks Orders active for order detail paths', async () => {
    const fixture = await render();
    const shell = fixture.componentInstance;
    shell.path.set('/orders/abc');
    expect(shell.isActive({ label: 'Orders', path: '/orders' })).toBe(true);
    expect(shell.isActive({ label: 'Batches', path: '/order-ops/batches' })).toBe(false);
  });

  it('opens the drawer and moves focus into it on narrow viewports', async () => {
    const fixture = await render();
    const shell = fixture.componentInstance;
    shell.isNarrow.set(true);
    revealMobileChrome(fixture.nativeElement);
    fixture.detectChanges();
    expect(shell.sidebarInert()).toBe(true);

    const close = fixture.nativeElement.querySelector('.nav-close') as HTMLButtonElement;
    const focusSpy = vi.spyOn(close, 'focus');
    shell.openMobileNav();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(shell.sidebarOpen()).toBe(true);
    expect(shell.sidebarInert()).toBe(false);
    expect(focusSpy).toHaveBeenCalled();
  });

  it('closes on Escape and restores focus to the menu control', async () => {
    const fixture = await render();
    const shell = fixture.componentInstance;
    shell.isNarrow.set(true);
    revealMobileChrome(fixture.nativeElement);
    fixture.detectChanges();

    const menu = fixture.nativeElement.querySelector('.sidebar-toggle') as HTMLButtonElement;
    const menuFocus = vi.spyOn(menu, 'focus');
    menu.focus();
    shell.openMobileNav();
    fixture.detectChanges();
    await fixture.whenStable();

    shell.onDocumentKeydown(new KeyboardEvent('keydown', { key: 'Escape' }));
    fixture.detectChanges();
    await fixture.whenStable();
    expect(shell.sidebarOpen()).toBe(false);
    expect(shell.sidebarInert()).toBe(true);
    expect(menuFocus).toHaveBeenCalled();
  });

  it('keeps Tab focus inside the open drawer', async () => {
    const fixture = await render();
    const shell = fixture.componentInstance;
    shell.isNarrow.set(true);
    revealMobileChrome(fixture.nativeElement);
    shell.openMobileNav();
    fixture.detectChanges();
    await fixture.whenStable();

    const focusables = Array.from(
      fixture.nativeElement.querySelectorAll(
        '#primary-nav a[href], #primary-nav button:not([disabled])',
      ),
    ) as HTMLElement[];
    expect(focusables.length).toBeGreaterThan(1);
    const firstFocus = vi.spyOn(focusables[0], 'focus');
    focusables[focusables.length - 1].focus();
    shell.onDocumentKeydown(new KeyboardEvent('keydown', { key: 'Tab' }));
    expect(firstFocus).toHaveBeenCalled();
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
