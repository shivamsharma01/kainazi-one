import { Component, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { Alert } from '../../shared';
import { loginValidationError } from '../../core/login-validation';

@Component({
  selector: 'app-login',
  imports: [FormsModule, RouterLink, Alert],
  templateUrl: './login.html',
  styleUrl: './auth-page.scss',
})
export class LoginPage {
  email = '';
  password = '';
  readonly error = signal<string | null>(null);
  readonly busy = signal(false);

  constructor(
    private readonly auth: AuthService,
    private readonly router: Router,
  ) {}

  async submit(): Promise<void> {
    const validation = loginValidationError(this.email, this.password);
    if (validation) {
      this.error.set(validation);
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.auth.login(this.email.trim(), this.password);
      await this.router.navigateByUrl('/home');
    } catch {
      this.error.set('Invalid email or password');
    } finally {
      this.busy.set(false);
    }
  }
}
