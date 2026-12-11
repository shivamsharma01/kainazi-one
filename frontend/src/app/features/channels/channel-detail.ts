import { DatePipe } from '@angular/common';
import { Component, OnInit, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { ChannelConnection } from './channel.models';
import { ChannelService } from './channel.service';

@Component({
  selector: 'app-channel-detail',
  imports: [RouterLink, DatePipe],
  templateUrl: './channel-detail.html',
  styleUrl: './channels.scss',
})
export class ChannelDetailPage implements OnInit {
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);
  readonly connection = signal<ChannelConnection | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly channels: ChannelService,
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

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }
}
