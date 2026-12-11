import { Component, OnInit, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ChannelConnection, ChannelPage } from './channel.models';
import { ChannelService } from './channel.service';

@Component({
  selector: 'app-channel-list',
  imports: [RouterLink],
  templateUrl: './channel-list.html',
  styleUrl: './channels.scss',
})
export class ChannelListPage implements OnInit {
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);
  readonly page = signal<ChannelPage | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly channels: ChannelService,
    private readonly router: Router,
  ) {}

  ngOnInit(): void {
    void this.load();
  }

  get isOwner(): boolean {
    return this.auth.user()?.role === 'OWNER';
  }

  async load(page = 0): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      if (!this.auth.user()) {
        await this.auth.loadMe();
      }
      this.page.set(await this.channels.list(page, 20));
    } catch {
      this.error.set('Could not load channel connections');
    } finally {
      this.loading.set(false);
    }
  }

  async setStatus(connection: ChannelConnection, status: 'ACTIVE' | 'INACTIVE'): Promise<void> {
    this.message.set(null);
    this.error.set(null);
    try {
      await this.channels.updateStatus(connection.id, status);
      this.message.set(status === 'ACTIVE' ? 'Connection activated' : 'Connection deactivated');
      await this.load(this.page()?.page ?? 0);
    } catch {
      this.error.set('Could not update connection status');
    }
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }
}
