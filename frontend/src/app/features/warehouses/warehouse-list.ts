import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { WarehousePage, WarehouseStatus } from './warehouse.models';
import { WarehouseService } from './warehouse.service';

@Component({
  selector: 'app-warehouse-list',
  imports: [FormsModule, RouterLink],
  templateUrl: './warehouse-list.html',
  styleUrl: './warehouses.scss',
})
export class WarehouseListPage implements OnInit {
  query = '';
  statusFilter: WarehouseStatus | '' = '';
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly page = signal<WarehousePage | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly warehouses: WarehouseService,
    private readonly router: Router,
  ) {}

  ngOnInit(): void {
    void this.load();
  }

  async load(page = 0): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      this.page.set(await this.warehouses.list(this.query, this.statusFilter, page, 20));
    } catch {
      this.error.set('Could not load warehouses');
    } finally {
      this.loading.set(false);
    }
  }

  async search(): Promise<void> {
    await this.load(0);
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }
}
