import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { AuthService } from '../../core/auth.service';
import { channelFormError } from './channel-validation';
import { ChannelType } from './channel.models';
import { ChannelService } from './channel.service';

@Component({
  selector: 'app-channel-form',
  imports: [FormsModule, RouterLink],
  templateUrl: './channel-form.html',
  styleUrl: './channels.scss',
})
export class ChannelFormPage implements OnInit {
  channelType: ChannelType | '' = '';
  displayName = '';
  externalAccountId = '';
  readonly error = signal<string | null>(null);
  readonly busy = signal(false);
  readonly loading = signal(false);
  readonly editingId = signal<string | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly channels: ChannelService,
    private readonly route: ActivatedRoute,
    private readonly router: Router,
  ) {}

  async ngOnInit(): Promise<void> {
    if (!this.auth.user()) {
      await this.auth.loadMe();
    }
    if (this.auth.user()?.role !== 'OWNER') {
      await this.router.navigateByUrl('/channels');
      return;
    }
    const id = this.route.snapshot.paramMap.get('id');
    if (!id) {
      return;
    }
    this.editingId.set(id);
    this.loading.set(true);
    try {
      const connection = await this.channels.get(id);
      this.channelType = connection.channelType;
      this.displayName = connection.displayName;
      this.externalAccountId = connection.externalAccountId ?? '';
    } catch {
      this.error.set('Could not load that channel connection');
    } finally {
      this.loading.set(false);
    }
  }

  async submit(): Promise<void> {
    const validation = channelFormError(
      {
        channelType: this.channelType,
        displayName: this.displayName,
        externalAccountId: this.externalAccountId,
      },
      !this.editingId(),
    );
    if (validation) {
      this.error.set(validation);
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    const externalAccountId = this.externalAccountId.trim() || undefined;
    try {
      const saved = this.editingId()
        ? await this.channels.update(this.editingId()!, {
            displayName: this.displayName.trim(),
            externalAccountId,
          })
        : await this.channels.create({
            channelType: this.channelType as ChannelType,
            displayName: this.displayName.trim(),
            externalAccountId,
          });
      await this.router.navigate(['/channels', saved.id], {
        state: { message: this.editingId() ? 'Connection updated' : 'Connection created' },
      });
    } catch (error) {
      const apiError = error as HttpErrorResponse;
      this.error.set(apiError.error?.error || 'Could not save the channel connection');
    } finally {
      this.busy.set(false);
    }
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }
}
