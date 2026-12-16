import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { Account, AuthService } from './auth.service';

const ACCOUNT: Account = { id: 'a1', email: 'agent@demo.vernudesk.test', displayName: 'Agent' };

/** Lets the awaited request of the previous step be sent before checking for the next one. */
const tick = () => new Promise((resolve) => setTimeout(resolve));

describe('AuthService', () => {
  let auth: AuthService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('restores the session: CSRF cookie first, then the account', async () => {
    const done = auth.initialize();
    http.expectOne('/api/auth/csrf').flush(null);
    await tick();
    http.expectOne('/api/auth/me').flush(ACCOUNT);
    await done;

    expect(auth.account()).toEqual(ACCOUNT);
    expect(auth.signedIn()).toBe(true);
  });

  it('starts signed out when there is no session', async () => {
    const done = auth.initialize();
    http.expectOne('/api/auth/csrf').flush(null);
    await tick();
    http.expectOne('/api/auth/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    await done;

    expect(auth.account()).toBeNull();
    expect(auth.signedIn()).toBe(false);
  });

  it('keeps the account returned by sign-in, and nothing in browser storage', async () => {
    const done = auth.signIn(ACCOUNT.email, 'secret-password');
    const request = http.expectOne('/api/auth/login');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ email: ACCOUNT.email, password: 'secret-password' });
    request.flush(ACCOUNT);
    await done;

    expect(auth.account()).toEqual(ACCOUNT);
    expect(localStorage.length).toBe(0);
    expect(sessionStorage.length).toBe(0);
  });

  it('forgets the account and fetches a new CSRF token after signing out', async () => {
    const signedIn = auth.signIn(ACCOUNT.email, 'secret-password');
    http.expectOne('/api/auth/login').flush(ACCOUNT);
    await signedIn;

    const done = auth.signOut();
    http.expectOne('/api/auth/logout').flush(null);
    await tick();
    expect(auth.account()).toBeNull();
    http.expectOne('/api/auth/csrf').flush(null);
    await done;
  });

  it('forgets the account when the session ends', async () => {
    const signedIn = auth.signIn(ACCOUNT.email, 'secret-password');
    http.expectOne('/api/auth/login').flush(ACCOUNT);
    await signedIn;

    auth.sessionEnded();

    expect(auth.signedIn()).toBe(false);
  });
});
