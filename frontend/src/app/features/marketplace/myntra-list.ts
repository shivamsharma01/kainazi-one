import { Component, OnInit, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ChannelConnection } from '../channels/channel.models';
import { ChannelService } from '../channels/channel.service';
import { Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge } from '../../shared';

@Component({
  selector: 'app-myntra-list',
  imports: [RouterLink, Alert, EmptyState, LoadingBlock, PageHeader, StatusBadge],
  templateUrl: './myntra-list.html',
  styleUrl: './marketplace.scss',
})
export class MyntraListPage implements OnInit {
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly connections = signal<ChannelConnection[]>([]);

  constructor(
    readonly auth: AuthService,
    private readonly channels: ChannelService,
    private readonly router: Router,
  ) {}

  ngOnInit(): void {
    void this.load();
  }

  async load(): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      const page = await this.channels.list(0, 100);
      this.connections.set(page.items.filter((item) => item.channelType === 'MYNTRA'));
    } catch {
      this.error.set('Could not load Myntra channel connections');
    } finally {
      this.loading.set(false);
    }
  }

  open(connection: ChannelConnection): void {
    void this.router.navigateByUrl(`/marketplace/myntra/${connection.id}`);
  }
}
