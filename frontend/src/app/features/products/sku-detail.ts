import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ChannelConnection } from '../channels/channel.models';
import { ChannelService } from '../channels/channel.service';
import { mappingFormError } from './product-validation';
import { MappingStatus, Sku, SkuMapping } from './product.models';
import { ProductService } from './product.service';

@Component({
  selector: 'app-sku-detail',
  imports: [FormsModule, RouterLink],
  templateUrl: './sku-detail.html',
  styleUrl: './products.scss',
})
export class SkuDetailPage implements OnInit {
  channelConnectionId = '';
  externalProductId = '';
  externalSkuId = '';
  editingMappingId: string | null = null;
  editExternalProductId = '';
  editExternalSkuId = '';
  editStatus: MappingStatus = 'ACTIVE';

  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);
  readonly sku = signal<Sku | null>(null);
  readonly mappings = signal<SkuMapping[]>([]);
  readonly connections = signal<ChannelConnection[]>([]);
  readonly busy = signal(false);

  constructor(
    readonly auth: AuthService,
    private readonly products: ProductService,
    private readonly channels: ChannelService,
    private readonly route: ActivatedRoute,
    private readonly router: Router,
  ) {}

  async ngOnInit(): Promise<void> {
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
        this.error.set('SKU not found');
        return;
      }
      this.sku.set(await this.products.getSku(id));
      this.mappings.set(await this.products.listMappings(id));
      const page = await this.channels.list(0, 100);
      this.connections.set(page.items);
    } catch {
      this.error.set('Could not load that SKU');
    } finally {
      this.loading.set(false);
    }
  }

  connectionName(id: string): string {
    return this.connections().find((connection) => connection.id === id)?.displayName ?? id;
  }

  async addMapping(): Promise<void> {
    const current = this.sku();
    if (!current) {
      return;
    }
    const validation = mappingFormError({
      channelConnectionId: this.channelConnectionId,
      externalProductId: this.externalProductId,
      externalSkuId: this.externalSkuId,
    });
    if (validation) {
      this.error.set(validation);
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.products.createMapping(current.id, {
        channelConnectionId: this.channelConnectionId,
        externalProductId: this.externalProductId.trim() || undefined,
        externalSkuId: this.externalSkuId.trim(),
      });
      this.channelConnectionId = '';
      this.externalProductId = '';
      this.externalSkuId = '';
      this.mappings.set(await this.products.listMappings(current.id));
      this.message.set('Mapping added');
    } catch (error) {
      this.error.set(this.apiMessage(error, 'Could not add the mapping'));
    } finally {
      this.busy.set(false);
    }
  }

  startEdit(mapping: SkuMapping): void {
    this.editingMappingId = mapping.id;
    this.editExternalProductId = mapping.externalProductId ?? '';
    this.editExternalSkuId = mapping.externalSkuId;
    this.editStatus = mapping.status;
  }

  async saveMapping(): Promise<void> {
    const current = this.sku();
    if (!current || !this.editingMappingId) {
      return;
    }
    if (!this.editExternalSkuId.trim()) {
      this.error.set('External SKU id is required');
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.products.updateMapping(this.editingMappingId, {
        externalProductId: this.editExternalProductId.trim() || undefined,
        externalSkuId: this.editExternalSkuId.trim(),
        status: this.editStatus,
      });
      this.mappings.set(await this.products.listMappings(current.id));
      this.editingMappingId = null;
      this.message.set('Mapping updated');
    } catch (error) {
      this.error.set(this.apiMessage(error, 'Could not update the mapping'));
    } finally {
      this.busy.set(false);
    }
  }

  async removeMapping(mapping: SkuMapping): Promise<void> {
    if (!confirm('Remove this channel mapping?')) {
      return;
    }
    const current = this.sku();
    if (!current) {
      return;
    }
    this.error.set(null);
    try {
      await this.products.deleteMapping(mapping.id);
      this.mappings.set(await this.products.listMappings(current.id));
      this.message.set('Mapping removed');
    } catch (error) {
      this.error.set(this.apiMessage(error, 'Could not remove the mapping'));
    }
  }

  async archiveSku(): Promise<void> {
    const current = this.sku();
    if (!current || !confirm('Archive this SKU?')) {
      return;
    }
    this.error.set(null);
    try {
      this.sku.set(await this.products.archiveSku(current.id));
      this.message.set('SKU archived');
    } catch (error) {
      this.error.set(this.apiMessage(error, 'Could not archive the SKU'));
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
