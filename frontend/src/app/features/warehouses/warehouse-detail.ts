import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ChannelConnection } from '../channels/channel.models';
import { ChannelService } from '../channels/channel.service';
import { warehouseMappingFormError } from './warehouse-validation';
import { Warehouse, WarehouseMapping, WarehouseMappingStatus, WarehouseStatus } from './warehouse.models';
import { WarehouseService } from './warehouse.service';

@Component({
  selector: 'app-warehouse-detail',
  imports: [FormsModule, RouterLink],
  templateUrl: './warehouse-detail.html',
  styleUrl: './warehouses.scss',
})
export class WarehouseDetailPage implements OnInit {
  channelConnectionId = '';
  externalWarehouseId = '';
  externalWarehouseName = '';
  editingMappingId: string | null = null;
  editExternalWarehouseId = '';
  editExternalWarehouseName = '';
  editStatus: WarehouseMappingStatus = 'ACTIVE';

  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);
  readonly warehouse = signal<Warehouse | null>(null);
  readonly mappings = signal<WarehouseMapping[]>([]);
  readonly connections = signal<ChannelConnection[]>([]);
  readonly busy = signal(false);

  constructor(
    readonly auth: AuthService,
    private readonly warehouses: WarehouseService,
    private readonly channels: ChannelService,
    private readonly route: ActivatedRoute,
    private readonly router: Router,
  ) {}

  async ngOnInit(): Promise<void> {
    const navigationMessage = history.state?.message;
    if (typeof navigationMessage === 'string') {
      this.message.set(navigationMessage);
    }
    await this.reload();
  }

  async reload(): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      const id = this.route.snapshot.paramMap.get('id');
      if (!id) {
        this.error.set('Warehouse not found');
        return;
      }
      this.warehouse.set(await this.warehouses.get(id));
      this.mappings.set(await this.warehouses.listMappings(id));
      const page = await this.channels.list(0, 100);
      this.connections.set(page.items);
    } catch {
      this.error.set('Could not load that warehouse');
    } finally {
      this.loading.set(false);
    }
  }

  connectionName(id: string): string {
    return this.connections().find((connection) => connection.id === id)?.displayName ?? id;
  }

  async setStatus(status: WarehouseStatus): Promise<void> {
    const current = this.warehouse();
    if (!current) {
      return;
    }
    const action = status === 'ACTIVE' ? 'activate' : 'deactivate';
    if (!confirm(`${action[0].toUpperCase()}${action.slice(1)} this warehouse?`)) {
      return;
    }
    this.error.set(null);
    try {
      this.warehouse.set(await this.warehouses.updateStatus(current.id, status));
      this.message.set(status === 'ACTIVE' ? 'Warehouse activated' : 'Warehouse deactivated');
    } catch (error) {
      this.error.set(this.apiMessage(error, 'Could not update warehouse status'));
    }
  }

  async addMapping(): Promise<void> {
    const current = this.warehouse();
    if (!current) {
      return;
    }
    const validation = warehouseMappingFormError({
      channelConnectionId: this.channelConnectionId,
      externalWarehouseId: this.externalWarehouseId,
      externalWarehouseName: this.externalWarehouseName,
    });
    if (validation) {
      this.error.set(validation);
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.warehouses.createMapping(current.id, {
        channelConnectionId: this.channelConnectionId,
        externalWarehouseId: this.externalWarehouseId.trim(),
        externalWarehouseName: this.externalWarehouseName.trim() || undefined,
      });
      this.channelConnectionId = '';
      this.externalWarehouseId = '';
      this.externalWarehouseName = '';
      this.warehouse.set(await this.warehouses.get(current.id));
      this.mappings.set(await this.warehouses.listMappings(current.id));
      this.message.set('Mapping added');
    } catch (error) {
      this.error.set(this.apiMessage(error, 'Could not add the mapping'));
    } finally {
      this.busy.set(false);
    }
  }

  startEdit(mapping: WarehouseMapping): void {
    this.editingMappingId = mapping.id;
    this.editExternalWarehouseId = mapping.externalWarehouseId;
    this.editExternalWarehouseName = mapping.externalWarehouseName ?? '';
    this.editStatus = mapping.status;
  }

  async saveMapping(): Promise<void> {
    const current = this.warehouse();
    if (!current || !this.editingMappingId) {
      return;
    }
    if (!this.editExternalWarehouseId.trim()) {
      this.error.set('External warehouse id is required');
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.warehouses.updateMapping(this.editingMappingId, {
        externalWarehouseId: this.editExternalWarehouseId.trim(),
        externalWarehouseName: this.editExternalWarehouseName.trim() || undefined,
        status: this.editStatus,
      });
      this.mappings.set(await this.warehouses.listMappings(current.id));
      this.editingMappingId = null;
      this.message.set('Mapping updated');
    } catch (error) {
      this.error.set(this.apiMessage(error, 'Could not update the mapping'));
    } finally {
      this.busy.set(false);
    }
  }

  async removeMapping(mapping: WarehouseMapping): Promise<void> {
    if (!confirm('Remove this channel warehouse mapping?')) {
      return;
    }
    const current = this.warehouse();
    if (!current) {
      return;
    }
    this.error.set(null);
    try {
      await this.warehouses.deleteMapping(mapping.id);
      this.warehouse.set(await this.warehouses.get(current.id));
      this.mappings.set(await this.warehouses.listMappings(current.id));
      this.message.set('Mapping removed');
    } catch (error) {
      this.error.set(this.apiMessage(error, 'Could not remove the mapping'));
    }
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }

  private apiMessage(error: unknown, fallback: string): string {
    const apiError = error as HttpErrorResponse;
    return apiError.error?.error || fallback;
  }
}
