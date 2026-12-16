import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { statusOf } from '../shared/problem';

/** The signed-in account, as returned by `/api/auth/me` and `/api/auth/login`. */
export interface Account {
  id: string;
  email: string;
  displayName: string;
}

/**
 * Session with a server-side cookie and CSRF protection (VD-033, ADR-0005).
 *
 * The browser keeps the `JSESSIONID` cookie (HttpOnly) and the `XSRF-TOKEN` cookie;
 * Angular's HttpClient copies the latter into the `X-XSRF-TOKEN` header of every
 * state-changing request. Nothing about the session is stored by this code: the account lives
 * in memory and is asked to the server again on every page load.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly current = signal<Account | null>(null);

  /** The signed-in account, or null. */
  readonly account = this.current.asReadonly();
  readonly signedIn = computed(() => this.current() !== null);

  /** Loads the CSRF cookie and the current session; called once when the app starts. */
  async initialize(): Promise<void> {
    try {
      await this.refreshCsrfToken();
      this.current.set(await firstValueFrom(this.http.get<Account>('/api/auth/me')));
    } catch (error) {
      if (statusOf(error) !== 401) {
        console.warn('Could not restore the session', error);
      }
      this.current.set(null);
    }
  }

  /** Signs in; the server rotates the CSRF token and sends the new cookie in this response. */
  async signIn(email: string, password: string): Promise<Account> {
    const account = await firstValueFrom(this.http.post<Account>('/api/auth/login', { email, password }));
    this.current.set(account);
    return account;
  }

  /** Signs out and fetches a fresh CSRF token, because signing out clears it. */
  async signOut(): Promise<void> {
    try {
      await firstValueFrom(this.http.post<void>('/api/auth/logout', null));
    } finally {
      this.current.set(null);
      await this.refreshCsrfToken().catch(() => undefined);
    }
  }

  /** Forgets the account after the server answered 401 (the session expired). */
  sessionEnded(): void {
    this.current.set(null);
  }

  private async refreshCsrfToken(): Promise<void> {
    await firstValueFrom(this.http.get('/api/auth/csrf'));
  }
}
