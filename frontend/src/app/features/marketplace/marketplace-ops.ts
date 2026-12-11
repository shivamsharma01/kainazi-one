import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { AdapterInfo, InboundEventPage, SyncPage } from './marketplace.models';
import { MarketplaceService } from './marketplace.service';

@Component({
  selector: 'app-marketplace-ops',
  imports: [FormsModule, RouterLink],
  templateUrl: './marketplace-ops.html',
  styleUrl: './marketplace.scss',
})
export class MarketplaceOpsPage implements OnInit {
  channelConnectionId = '';
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly adapters = signal<AdapterInfo[]>([]);
  readonly syncPage = signal<SyncPage | null>(null);
  readonly eventPage = signal<InboundEventPage | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly marketplace: MarketplaceService,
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
      const connectionId = this.channelConnectionId.trim() || undefined;
      const [adapters, syncPage, eventPage] = await Promise.all([
        this.marketplace.listAdapters(),
        this.marketplace.listSync(connectionId, page, 20),
        this.marketplace.listEvents(connectionId, page, 20),
      ]);
      this.adapters.set(adapters);
      this.syncPage.set(syncPage);
      this.eventPage.set(eventPage);
    } catch {
      this.error.set('Could not load marketplace operations');
    } finally {
      this.loading.set(false);
    }
  }

  async replay(eventId: string): Promise<void> {
    this.error.set(null);
    try {
      await this.marketplace.replayEvent(eventId);
      await this.load(this.eventPage()?.page ?? 0);
    } catch {
      this.error.set('Could not replay inbound event');
    }
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }
}
