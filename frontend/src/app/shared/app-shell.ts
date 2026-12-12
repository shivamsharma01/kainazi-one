import { Component, OnInit, computed, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs/operators';
import { AuthService } from '../core/auth.service';

interface NavItem {
  label: string;
  path: string;
  match?: string;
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

  readonly groups: NavGroup[] = [
    {
      label: 'Work',
      items: [
        { label: 'Orders', path: '/orders', match: '/orders' },
        { label: 'Batches', path: '/order-ops/batches', match: '/order-ops/batches' },
        { label: 'Exceptions', path: '/order-ops/exceptions', match: '/order-ops/exceptions' },
        { label: 'Fulfillment', path: '/fulfillment', match: '/fulfillment' },
      ],
    },
    {
      label: 'Catalog',
      items: [
        { label: 'Products', path: '/products', match: '/products' },
        { label: 'Warehouses', path: '/warehouses', match: '/warehouses' },
        { label: 'Inventory', path: '/inventory', match: '/inventory' },
      ],
    },
    {
      label: 'Network',
      items: [
        { label: 'Channels', path: '/channels', match: '/channels' },
        { label: 'Marketplace', path: '/marketplace', match: '/marketplace' },
        { label: 'Shipping', path: '/shipping', match: '/shipping' },
        { label: 'Returns', path: '/returns', match: '/returns' },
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

  constructor(
    readonly auth: AuthService,
    private readonly router: Router,
  ) {}

  ngOnInit(): void {
    this.path.set(this.router.url);
    this.router.events.pipe(filter((e): e is NavigationEnd => e instanceof NavigationEnd)).subscribe((e) => {
      this.path.set(e.urlAfterRedirects);
      this.sidebarOpen.set(false);
    });
    void this.auth.loadMe().catch(() => undefined);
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
    this.sidebarOpen.update((v) => !v);
  }

  toggleCollapsed(): void {
    this.sidebarCollapsed.update((v) => !v);
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }
}
