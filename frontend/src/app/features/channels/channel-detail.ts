import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { MarketplaceService } from '../marketplace/marketplace.service';
import { ChannelConnection } from './channel.models';
import { ChannelService } from './channel.service';
import { Alert, LoadingBlock, PageHeader, StatusBadge } from '../../shared';

@Component({
  selector: 'app-channel-detail',
  imports: [RouterLink, DatePipe, FormsModule, Alert, LoadingBlock, PageHeader, StatusBadge],
  templateUrl: './channel-detail.html',
  styleUrl: './channels.scss',
})
export class ChannelDetailPage implements OnInit {
  authType = 'API_KEY';
  credentialsJson = '';
  externalOrderId = '';
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);
  readonly connection = signal<ChannelConnection | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly channels: ChannelService,
    private readonly marketplace: MarketplaceService,
    private readonly route: ActivatedRoute,
    private readonly router: Router,
  ) {}

  get isOwner(): boolean {
    return this.auth.user()?.role === 'OWNER';
  }

  async ngOnInit(): Promise<void> {
    const navigationMessage = history.state?.message;
    if (typeof navigationMessage === 'string') {
      this.message.set(navigationMessage);
    }
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      const id = this.route.snapshot.paramMap.get('id');
      if (!id) {
        this.error.set('Channel connection not found');
        return;
      }
      this.connection.set(await this.channels.get(id));
    } catch {
      this.error.set('Could not load that channel connection');
    } finally {
      this.loading.set(false);
    }
  }

  async setStatus(status: 'ACTIVE' | 'INACTIVE'): Promise<void> {
    const current = this.connection();
    if (!current) {
      return;
    }
    this.error.set(null);
    try {
      this.connection.set(await this.channels.updateStatus(current.id, status));
      this.message.set(status === 'ACTIVE' ? 'Connection activated' : 'Connection deactivated');
    } catch {
      this.error.set('Could not update connection status');
    }
  }

  async saveCredentials(): Promise<void> {
    const current = this.connection();
    if (!current || !this.credentialsJson.trim()) {
      this.error.set('Credentials JSON is required');
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      this.connection.set(
        await this.marketplace.upsertCredentials(current.id, {
          authType: this.authType,
          credentialsJson: this.credentialsJson.trim(),
        }),
      );
      this.credentialsJson = '';
      this.message.set('Credentials saved (encrypted at rest)');
    } catch (error) {
      const apiError = error as HttpErrorResponse;
      this.error.set(apiError.error?.error || 'Could not save credentials');
    } finally {
      this.busy.set(false);
    }
  }

  async authenticate(): Promise<void> {
    const current = this.connection();
    if (!current) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      this.connection.set(await this.marketplace.authenticate(current.id));
      this.message.set('Authentication succeeded');
    } catch (error) {
      const apiError = error as HttpErrorResponse;
      this.error.set(apiError.error?.error || 'Authentication failed');
    } finally {
      this.busy.set(false);
    }
  }

  async importOrder(): Promise<void> {
    const current = this.connection();
    if (!current || !this.externalOrderId.trim()) {
      this.error.set('External order id is required');
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      const result = await this.marketplace.importOrder(current.id, this.externalOrderId.trim());
      this.message.set(`Imported order ${result.order.id}`);
      await this.router.navigate(['/orders', result.order.id]);
    } catch (error) {
      const apiError = error as HttpErrorResponse;
      this.error.set(apiError.error?.error || 'Order import failed');
    } finally {
      this.busy.set(false);
    }
  }
}
