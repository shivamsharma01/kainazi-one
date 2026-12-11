import { Component, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';

@Component({
  selector: 'app-home',
  imports: [FormsModule, RouterLink],
  templateUrl: './home.html',
  styleUrl: './home.scss',
})
export class HomePage implements OnInit {
  memberEmail = '';
  memberName = '';
  memberPassword = '';
  readonly message = signal<string | null>(null);
  readonly error = signal<string | null>(null);

  constructor(
    readonly auth: AuthService,
    private readonly router: Router,
  ) {}

  ngOnInit(): void {
    void this.auth.loadMe().catch(() => this.error.set('Could not load the current user'));
  }

  async addMember(): Promise<void> {
    this.message.set(null);
    this.error.set(null);
    try {
      const created = await this.auth.createMember({
        email: this.memberEmail.trim(),
        displayName: this.memberName.trim(),
        password: this.memberPassword,
      });
      this.message.set(`Added ${created.displayName} as a member`);
      this.memberEmail = '';
      this.memberName = '';
      this.memberPassword = '';
    } catch {
      this.error.set('Could not add that member');
    }
  }

  async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigateByUrl('/login');
  }
}
