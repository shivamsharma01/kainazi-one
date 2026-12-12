import { Component, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { Alert } from '../../shared';

@Component({
  selector: 'app-register',
  imports: [FormsModule, RouterLink, Alert],
  templateUrl: './register.html',
  styleUrl: './auth-page.scss',
})
export class RegisterPage {
  companyName = '';
  displayName = '';
  email = '';
  password = '';
  readonly error = signal<string | null>(null);
  readonly busy = signal(false);

  constructor(
    private readonly auth: AuthService,
    private readonly router: Router,
  ) {}

  async submit(): Promise<void> {
    if (!this.companyName.trim() || !this.displayName.trim() || !this.email.includes('@')) {
      this.error.set('Company name, your name, and a valid email are required');
      return;
    }
    if (this.password.length < 8) {
      this.error.set('Password must be at least 8 characters');
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.auth.register({
        companyName: this.companyName.trim(),
        displayName: this.displayName.trim(),
        email: this.email.trim(),
        password: this.password,
      });
      await this.router.navigateByUrl('/home');
    } catch {
      this.error.set('Could not create the company. The email may already be in use.');
    } finally {
      this.busy.set(false);
    }
  }
}
