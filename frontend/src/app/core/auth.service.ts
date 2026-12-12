import { HttpClient } from '@angular/common/http';
import { Injectable, computed, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { CurrentUser, MemberResponse, TokenResponse } from './auth.models';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly accessToken = signal<string | null>(null);
  private readonly currentUser = signal<CurrentUser | null>(null);
  private restorePromise: Promise<boolean> | null = null;
  /** Shared in-flight refresh so concurrent 401s trigger one /api/auth/refresh. */
  private refreshPromise: Promise<boolean> | null = null;

  readonly user = this.currentUser.asReadonly();
  readonly isAuthenticated = computed(() => this.accessToken() !== null);

  constructor(private readonly http: HttpClient) {}

  token(): string | null {
    return this.accessToken();
  }

  async register(payload: {
    companyName: string;
    displayName: string;
    email: string;
    password: string;
  }): Promise<void> {
    const response = await firstValueFrom(
      this.http.post<TokenResponse>('/api/auth/register', payload, { withCredentials: true }),
    );
    this.accept(response);
  }

  async login(email: string, password: string): Promise<void> {
    const response = await firstValueFrom(
      this.http.post<TokenResponse>('/api/auth/login', { email, password }, { withCredentials: true }),
    );
    this.accept(response);
  }

  async restoreSession(): Promise<boolean> {
    if (this.accessToken()) {
      return true;
    }
    if (!this.restorePromise) {
      this.restorePromise = this.refresh().finally(() => {
        this.restorePromise = null;
      });
    }
    return this.restorePromise;
  }

  async refresh(): Promise<boolean> {
    if (!this.refreshPromise) {
      this.refreshPromise = this.performRefresh().finally(() => {
        this.refreshPromise = null;
      });
    }
    return this.refreshPromise;
  }

  async logout(): Promise<void> {
    try {
      await firstValueFrom(this.http.post('/api/auth/logout', {}, { withCredentials: true }));
    } finally {
      this.clear();
    }
  }

  async loadMe(): Promise<CurrentUser> {
    const user = await firstValueFrom(this.http.get<CurrentUser>('/api/me'));
    this.currentUser.set(user);
    return user;
  }

  async createMember(payload: {
    email: string;
    displayName: string;
    password: string;
  }): Promise<MemberResponse> {
    return firstValueFrom(this.http.post<MemberResponse>('/api/users', payload));
  }

  private async performRefresh(): Promise<boolean> {
    try {
      const response = await firstValueFrom(
        this.http.post<TokenResponse>('/api/auth/refresh', {}, { withCredentials: true }),
      );
      this.accept(response);
      return true;
    } catch {
      this.clear();
      return false;
    }
  }

  private accept(response: TokenResponse): void {
    this.accessToken.set(response.accessToken);
    this.currentUser.set(response.user);
  }

  private clear(): void {
    this.accessToken.set(null);
    this.currentUser.set(null);
  }
}
