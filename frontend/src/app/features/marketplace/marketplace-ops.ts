import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { parseApiError } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import { Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge } from '../../shared';
import { AdapterInfo, InboundEventPage, SyncPage } from './marketplace.models';
import { MarketplaceService } from './marketplace.service';

@Component({
  selector: 'app-marketplace-ops',
  imports: [FormsModule, RouterLink, Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge],
  templateUrl: './marketplace-ops.html',
  styleUrl: './marketplace.scss',
})
export class MarketplaceOpsPage implements OnInit {
  channelConnectionId = '';
  appliedConnectionId = '';
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly adapters = signal<AdapterInfo[]>([]);
  readonly syncPage = signal<SyncPage | null>(null);
  readonly eventPage = signal<InboundEventPage | null>(null);
  syncPageIndex = 0;
  eventPageIndex = 0;

  constructor(
    readonly auth: AuthService,
    private readonly marketplace: MarketplaceService,
  ) {}

  ngOnInit(): void {
    void this.load();
  }

  async load(syncPage = 0, eventPage = 0): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      const connectionId = this.channelConnectionId.trim() || undefined;
      const [adapters, sync, events] = await Promise.all([
        this.marketplace.listAdapters(),
        this.marketplace.listSync(connectionId, syncPage, 20),
        this.marketplace.listEvents(connectionId, eventPage, 20),
      ]);
      this.adapters.set(adapters);
      this.syncPage.set(sync);
      this.eventPage.set(events);
      this.syncPageIndex = sync.page;
      this.eventPageIndex = events.page;
      this.appliedConnectionId = this.channelConnectionId.trim();
    } catch (error) {
      this.error.set(parseApiError(error, 'Could not load marketplace operations').message);
      this.syncPage.set(null);
      this.eventPage.set(null);
      this.adapters.set([]);
    } finally {
      this.loading.set(false);
    }
  }

  async applyFilter(): Promise<void> {
    await this.load(0, 0);
  }

  async loadSyncPage(page: number): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      const connectionId = this.appliedConnectionId || undefined;
      this.syncPage.set(await this.marketplace.listSync(connectionId, page, 20));
      this.syncPageIndex = page;
    } catch (error) {
      this.error.set(parseApiError(error, 'Could not load sync history').message);
      this.syncPage.set(null);
    } finally {
      this.loading.set(false);
    }
  }

  async loadEventPage(page: number): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      const connectionId = this.appliedConnectionId || undefined;
      this.eventPage.set(await this.marketplace.listEvents(connectionId, page, 20));
      this.eventPageIndex = page;
    } catch (error) {
      this.error.set(parseApiError(error, 'Could not load inbound events').message);
      this.eventPage.set(null);
    } finally {
      this.loading.set(false);
    }
  }

  async replay(eventId: string): Promise<void> {
    this.error.set(null);
    try {
      await this.marketplace.replayEvent(eventId);
      await this.loadEventPage(this.eventPageIndex);
    } catch (error) {
      this.error.set(parseApiError(error, 'Could not replay inbound event').message);
    }
  }
}
