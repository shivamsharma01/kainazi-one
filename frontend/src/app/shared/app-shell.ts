import { Component, ElementRef, HostListener, OnInit, ViewChild, computed, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs/operators';
import { AuthService } from '../core/auth.service';

interface NavItem {
  label: string;
  path: string;
  match?: string;
  icon?: string;
}

interface NavGroup {
  label: string;
  items: NavItem[];
}

@Component({
  selector: 'app-shell',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './app-shell.html',
  styleUrl: './app-shell.scss',
})
export class AppShell implements OnInit {
  readonly sidebarOpen = signal(false);
  readonly sidebarCollapsed = signal(false);
  readonly path = signal('');
  readonly isNarrow = signal(false);

  @ViewChild('sidebarEl') sidebarEl?: ElementRef<HTMLElement>;
  @ViewChild('menuToggle') menuToggle?: ElementRef<HTMLButtonElement>;
  @ViewChild('navClose') navClose?: ElementRef<HTMLButtonElement>;
  @ViewChild('mainContent') mainContent?: ElementRef<HTMLElement>;

  private focusBeforeOpen: HTMLElement | null = null;

  readonly groups: NavGroup[] = [
    {
      label: 'Work',
      items: [
        { label: 'Orders', path: '/orders', match: '/orders', icon: 'orders' },
        { label: 'Batches', path: '/order-ops/batches', match: '/order-ops/batches', icon: 'batches' },
        { label: 'Exceptions', path: '/order-ops/exceptions', match: '/order-ops/exceptions', icon: 'exceptions' },
        { label: 'Fulfillment', path: '/fulfillment', match: '/fulfillment', icon: 'fulfillment' },
      ],
    },
    {
      label: 'Catalog',
      items: [
        { label: 'Products', path: '/products', match: '/products', icon: 'products' },
        { label: 'Warehouses', path: '/warehouses', match: '/warehouses', icon: 'warehouses' },
        { label: 'Inventory', path: '/inventory', match: '/inventory', icon: 'inventory' },
      ],
    },
    {
      label: 'Network',
      items: [
        { label: 'Channels', path: '/channels', match: '/channels', icon: 'channels' },
        { label: 'Marketplace', path: '/marketplace', match: '/marketplace', icon: 'marketplace' },
        { label: 'Shipping', path: '/shipping', match: '/shipping', icon: 'shipping' },
        { label: 'Returns', path: '/returns', match: '/returns', icon: 'returns' },
      ],
    },
  ];

  readonly userLabel = computed(() => {
    const user = this.auth.user();
    if (!user) {
      return 'Account';
    }
    return user.displayName || user.email;
  });

  readonly tenantLabel = computed(() => this.auth.user()?.tenantName || 'Workspace');

  readonly greeting = computed(() => {
    const name = this.auth.user()?.displayName?.trim();
    const hour = new Date().getHours();
    const hello = hour < 12 ? 'Good morning' : hour < 17 ? 'Good afternoon' : 'Good evening';
    return name ? `${hello}, ${name}` : hello;
  });

  readonly userInitial = computed(() => {
    const first = this.userLabel().trim().charAt(0);
    return first ? first.toUpperCase() : 'A';
  });

  /** Closed mobile drawer must not expose controls to keyboard/AT. */
  readonly sidebarInert = computed(() => this.isNarrow() && !this.sidebarOpen());

  constructor(
    readonly auth: AuthService,
    private readonly router: Router,
  ) {}

  ngOnInit(): void {
    this.updateViewport();
    this.path.set(this.router.url);
    this.router.events.pipe(filter((e): e is NavigationEnd => e instanceof NavigationEnd)).subscribe((e) => {
      this.path.set(e.urlAfterRedirects);
      if (this.sidebarOpen()) {
        this.closeMobileNav(false);
      }
      queueMicrotask(() => this.focusMain());
    });
    void this.auth.loadMe().catch(() => undefined);
  }

  @HostListener('window:resize')
  onResize(): void {
    this.updateViewport();
  }

  @HostListener('document:keydown', ['$event'])
  onDocumentKeydown(event: KeyboardEvent): void {
    if (!this.sidebarOpen() || !this.isNarrow()) {
      return;
    }
    if (event.key === 'Escape') {
      event.preventDefault();
      this.closeMobileNav(true);
      return;
    }
    if (event.key !== 'Tab') {
      return;
    }
    const focusables = this.focusableInSidebar();
    if (!focusables.length) {
      return;
    }
    const first = focusables[0];
    const last = focusables[focusables.length - 1];
    const active = document.activeElement as HTMLElement | null;
    if (event.shiftKey && active === first) {
      event.preventDefault();
      last.focus();
    } else if (!event.shiftKey && active === last) {
      event.preventDefault();
      first.focus();
    }
  }

  isActive(item: NavItem): boolean {
    const url = this.path();
    if (item.path === '/orders') {
      return url === '/orders' || url.startsWith('/orders/') || url.startsWith('/orders?');
    }
    if (item.path === '/marketplace') {
      return url === '/marketplace' || url.startsWith('/marketplace/');
    }
    return url === item.path || url.startsWith(item.path + '/') || url.startsWith(item.path + '?');
  }

  toggleMobileNav(): void {
    if (this.sidebarOpen()) {
      this.closeMobileNav(true);
    } else {
      this.openMobileNav();
    }
  }

  openMobileNav(): void {
    this.focusBeforeOpen = (document.activeElement as HTMLElement) || this.menuToggle?.nativeElement || null;
    this.sidebarOpen.set(true);
    queueMicrotask(() => {
      (this.navClose?.nativeElement || this.focusableInSidebar()[0])?.focus();
    });
  }

  closeMobileNav(restoreFocus: boolean): void {
    this.sidebarOpen.set(false);
    if (restoreFocus) {
      queueMicrotask(() => {
        (this.focusBeforeOpen || this.menuToggle?.nativeElement)?.focus();
        this.focusBeforeOpen = null;
      });
    } else {
      this.focusBeforeOpen = null;
    }
  }

  toggleCollapsed(): void {
    this.sidebarCollapsed.update((v) => !v);
  }

  skipToMain(event: Event): void {
    event.preventDefault();
    this.focusMain();
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }

  private focusMain(): void {
    const main = this.mainContent?.nativeElement;
    if (!main) {
      return;
    }
    main.focus({ preventScroll: true });
  }

  private updateViewport(): void {
    const narrow = typeof window !== 'undefined' && window.matchMedia('(max-width: 960px)').matches;
    this.isNarrow.set(narrow);
    if (!narrow && this.sidebarOpen()) {
      this.sidebarOpen.set(false);
    }
  }

  private focusableInSidebar(): HTMLElement[] {
    const root = this.sidebarEl?.nativeElement;
    if (!root) {
      return [];
    }
    return Array.from(
      root.querySelectorAll<HTMLElement>(
        'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])',
      ),
    ).filter((el) => !el.hasAttribute('disabled') && el.getAttribute('aria-hidden') !== 'true');
  }
}
