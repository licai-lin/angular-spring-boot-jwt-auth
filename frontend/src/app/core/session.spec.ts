import { TestBed } from '@angular/core/testing';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { apiOrigin } from '../../api-origin';
import { routes } from '../app.routes';
import { Account } from './account';
import { apiInterceptor, RequestHistory } from './api';

describe('AuthDemo session', () => {
  let http: HttpTestingController;
  let account: Account;
  const endpoint = (action: string) => apiOrigin + '/api/v1/auth/' + action;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter(routes),
        provideHttpClient(withInterceptors([apiInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    // Account starts its countdown when first requested.
  });
  afterEach(() => {
    vi.useRealTimers();
    http.verify();
  });

  it('redirects unauthenticated visitors to login', async () => {
    const harness = await RouterTestingHarness.create('/profile');
    expect(TestBed.inject(Router).url).toBe('/login');
    expect(harness.routeNativeElement?.querySelector('h1')?.textContent).toContain('Welcome back');
  });

  async function login() {
    account = TestBed.inject(Account);
    const done = account.login({ email: 'test@example.com', password: 'test-secret' });
    const request = http.expectOne(endpoint('login'));
    expect(request.request.headers.has('Authorization')).toBe(false);
    request.flush({ accessToken: 'access-one', refreshToken: 'refresh-one', expiresIn: 31 });
    await done;
  }

  it('shares renewal between the countdown and manual refresh, then logs out with the new pair', async () => {
    vi.useFakeTimers();
    await login();
    await vi.advanceTimersByTimeAsync(2000);
    await account.refresh();
    const refresh = http.expectOne(endpoint('refresh'));
    expect(refresh.request.body.refreshToken).toBe('refresh-one');
    refresh.flush({ accessToken: 'access-two', refreshToken: 'refresh-two', expiresIn: 900 });
    await vi.advanceTimersByTimeAsync(1);
    vi.useRealTimers();
    const done = account.logout();
    const logout = http.expectOne(endpoint('logout'));
    expect(logout.request.headers.get('Authorization')).toBe('Bearer access-two');
    expect(logout.request.body.refreshToken).toBe('refresh-two');
    logout.flush(null, { status: 204, statusText: 'No Content' });
    await done;
    expect(account.signedIn()).toBe(false);
    expect(account.claims()).toBeNull();
    const rows = TestBed.inject(RequestHistory).entries();
    expect(rows).toHaveLength(3);
    expect(JSON.stringify(rows)).not.toMatch(
      /secret|access-one|refresh-one|refresh-two|example.com/,
    );
  });

  it('clears the session without replaying an uncertain refresh', async () => {
    await login();
    const done = account.refresh();
    http.expectOne(endpoint('refresh')).error(new ProgressEvent('error'));
    await done;
    await account.refresh();
    expect(account.signedIn()).toBe(false);
    expect(account.notice()).toContain('log in again');
  });
});
