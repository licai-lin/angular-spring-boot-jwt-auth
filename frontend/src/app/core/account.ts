import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { DestroyRef, inject, Injectable, signal, computed } from '@angular/core';
import { Router } from '@angular/router';
import { firstValueFrom, Observable } from 'rxjs';

export interface Details {
  displayName: string | null;
  timezone: string;
}
export interface Profile extends Details {
  id: number;
  email: string;
}
interface Credentials {
  email: string;
  password: string;
}
interface Tokens {
  accessToken: string;
  refreshToken: string;
  expiresIn: number;
}
const api = '/api/v1';

@Injectable({ providedIn: 'root' })
export class Account {
  private http = inject(HttpClient);
  private router = inject(Router);
  private tokens = signal<Tokens | null>(null);
  readonly signedIn = computed(() => !!this.tokens());
  private sessionId = 0;
  private refreshing?: Promise<Tokens>;
  readonly notice = signal('');
  readonly busy = signal(false);

  readonly seconds = signal(0);
  readonly refreshError = signal('');
  private expiresAt = 0;
  private retryAt = 0;

  // Decode only for display. Spring Security verifies the signature and checks the claims.
  readonly claims = computed(() => {
    const payload = this.tokens()?.accessToken.split('.')[1];
    if (!payload) return null;
    const bytes = atob(payload.replace(/-/g, '+').replace(/_/g, '/'));
    return JSON.parse(new TextDecoder().decode(Uint8Array.from(bytes, c => c.charCodeAt(0))));
  });

  constructor() {
    const timer = setInterval(() => {
      if (!this.signedIn()) return;
      this.seconds.set(Math.max(0, Math.ceil((this.expiresAt - Date.now()) / 1000)));
      if (this.seconds() <= 30 && Date.now() >= this.retryAt) void this.refresh();
    }, 1000);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }

  private save(pair: Tokens) {
    this.tokens.set(pair);
    this.seconds.set(pair.expiresIn);
    this.expiresAt = Date.now() + pair.expiresIn * 1000;
    this.refreshError.set('');
    this.retryAt = 0;
  }

  // Manual renewal, the countdown and 401 retries share one single-use refresh request.
  async refresh() {
    const current = this.tokens();
    if (!current || this.busy() || this.refreshing) return;
    this.busy.set(true);
    try {
      await (this.refreshing = this.rotate(current));
    } catch (error) {
      if (this.tokens() === current) {
        const delay = error instanceof HttpErrorResponse ? Number(error.headers.get('Retry-After')) : 0;
        this.retryAt = Date.now() + (delay > 0 ? delay : 60) * 1000;
        this.refreshError.set(errorMessage(error));
      }
    } finally {
      this.busy.set(false);
    }
  }

  register(data: Credentials & Details) {
    return firstValueFrom(this.http.post<Profile>(api + '/auth/register', data));
  }

  async login(data: Credentials) {
    this.save(await firstValueFrom(this.http.post<Tokens>(api + '/auth/login', data)));
  }

  profile() {
    return this.authorized((headers) => this.http.get<Profile>(api + '/users/me', { headers }));
  }

  update(data: Partial<Details>) {
    return this.authorized((headers) =>
      this.http.patch<Profile>(api + '/users/me', data, { headers }),
    );
  }

  async changePassword(currentPassword: string, newPassword: string) {
    await this.authorized((headers) =>
      this.http.post<void>(
        api + '/users/me/change-password',
        { currentPassword, newPassword },
        { headers },
      ),
    );
    this.end('Password changed. Log in with your new password.');
  }

  forgotPassword(email: string) {
    return firstValueFrom(this.http.post<void>(api + '/auth/forgot-password', { email }));
  }

  async resetPassword(token: string, newPassword: string) {
    await firstValueFrom(
      this.http.post<void>(api + '/auth/reset-password', { token, newPassword }),
    );
    this.end('Password reset. Log in with your new password.');
  }

  async logout() {
    await this.authorized((headers, refreshToken) =>
      this.http.post<void>(api + '/auth/logout', { refreshToken }, { headers }),
    );
    this.end('');
  }

  private end(message: string) {
    this.sessionId++;
    this.refreshing = undefined;
    this.tokens.set(null);
    this.notice.set(message);
    void this.router.navigateByUrl('/login');
  }

  private async authorized<T>(
    request: (headers: { Authorization: string }, refreshToken: string) => Observable<T>,
  ) {
    const send = (pair: Tokens) =>
      firstValueFrom(request({ Authorization: 'Bearer ' + pair.accessToken }, pair.refreshToken));
    const sessionId = this.sessionId;
    const original = this.tokens();
    if (!original) throw new Error('Please log in.');
    try {
      return await send(original);
    } catch (error) {
      if (!(error instanceof HttpErrorResponse) || error.status !== 401) throw error;
    }
    // A concurrent request may already have rotated this single-use credential.
    const current = this.tokens();
    if (!current || sessionId !== this.sessionId) throw new Error('Session ended.');
    const replacement =
      current === original ? await (this.refreshing ??= this.rotate(original)) : current;
    try {
      return await send(replacement);
    } catch (error) {
      if (
        error instanceof HttpErrorResponse &&
        error.status === 401 &&
        this.tokens() === replacement
      )
        this.end('Your session expired. Please log in again.');
      throw error;
    }
  }

  private async rotate(pair: Tokens) {
    const sessionId = this.sessionId;

    try {

      const next = await firstValueFrom(
        this.http.post<Tokens>(api + '/auth/refresh', { refreshToken: pair.refreshToken }),
      );

      // Logout may have completed while the refresh was in flight.
      if (sessionId !== this.sessionId) throw new Error('Session ended.');
      this.save(next);
      return next;

    } catch (error) {
      
      if (sessionId !== this.sessionId) throw error;

      // A lost response may mean the server has already consumed the token.
      if (!(error instanceof HttpErrorResponse && error.status === 429)) {
        
        this.end(
          error instanceof HttpErrorResponse && error.status === 401
            ? 'Your session expired. Please log in again.'
            : 'Could not renew your session. Please log in again.',
        );
      }
      throw error;
    } finally {
      if (sessionId === this.sessionId) this.refreshing = undefined;
    }
  }
}

export function errorMessage(error: unknown): string {
  if (!(error instanceof HttpErrorResponse)) return 'Something went wrong. Please try again.';
  if (error.status === 429) {
    const seconds = error.headers.get('Retry-After');
    return seconds
      ? 'Too many attempts. Try again in ' + seconds + ' seconds.'
      : 'Too many attempts. Please try later.';
  }
  if (error.status === 401) return 'Incorrect email or password.';
  if (error.status === 409) return 'This email is already registered.';
  if (error.status === 0 || error.status >= 500)
    return 'Cannot reach the service. Check the backend and try again.';
  return (
    error.error?.errors?.[0]?.message ||
    error.error?.detail ||
    'Please check your details and try again.'
  );
}
