import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { beforeEach, afterEach, describe, it, expect, vi } from 'vitest';
import { Account } from './core/account';
import { routes } from './app.routes';

describe('AuthDemo account', () => {
  let http: HttpTestingController;
  let account: Account;
  const me = '/api/v1/users/me';
  const refresh = '/api/v1/auth/refresh';
  const unauthorized = { status: 401, statusText: 'Unauthorized' };
  const patch = { displayName: null };
  const pair = { accessToken: 'next', refreshToken: 'rotated' };
  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter(routes)],
    });
    http = TestBed.inject(HttpTestingController);
    account = TestBed.inject(Account);
    const login = account.login({ email: 'test@example.org', password: crypto.randomUUID() });
    http.expectOne('/api/v1/auth/login').flush({ accessToken: 'old', refreshToken: 'original' });
    await login;
  });
  afterEach(() => http.verify());

  it.each([
    ['Asia/Singapore', 'Asia/Singapore'],
    ['', 'UTC'],
  ])('registers with device zone "%s" without asking for a time zone', async (device, expected) => {
    const logout = account.logout();
    http.expectOne('/api/v1/auth/logout').flush(null);
    await logout;
    const harness = await RouterTestingHarness.create('/register');
    const form = harness.routeNativeElement!.querySelector('form')!;
    expect(form.querySelector('[name="timezone"]')).toBeNull();
    form.querySelector<HTMLInputElement>('#email')!.value = 'test@example.org';
    const password = form.querySelector<HTMLInputElement>('#password')!;
    password.value = 'Abcdef!';
    form.requestSubmit();
    harness.detectChanges();
    expect(form.querySelector('[role="alert"]')?.textContent).toContain('8–24');
    http.expectNone('/api/v1/auth/register');
    password.value = 'Abcdefgh';
    form.requestSubmit();
    harness.detectChanges();
    expect(form.querySelector('[role="alert"]')?.textContent).toContain('special character');
    http.expectNone('/api/v1/auth/register');
    password.value = ' Abcde! ';
    const options = Intl.DateTimeFormat().resolvedOptions();
    const zone = vi.spyOn(Intl.DateTimeFormat.prototype, 'resolvedOptions')
      .mockReturnValue({ ...options, timeZone: device });
    try {
      form.requestSubmit();
    } finally {
      zone.mockRestore();
    }
    const request = http.expectOne({ method: 'POST', url: '/api/v1/auth/register' });
    expect(request.request.body.password).toBe(' Abcde! ');
    expect(request.request.body.timezone).toBe(expected);
    request.flush({ id: 1, email: 'test@example.org', displayName: null, timezone: expected });
    await harness.fixture.whenStable();
  });

  it.each(['change', 'reset'])('validates new passwords on the %s form', async (mode) => {
    const token = 'a'.repeat(43);
    const legacy = 'a'.repeat(128);
    const reset = mode === 'reset';
    if (reset) {
      const logout = account.logout();
      http.expectOne('/api/v1/auth/logout').flush(null);
      await logout;
    }
    const path = reset ? '/reset-password#token=' + token : '/profile/change-password';
    const url = reset ? '/api/v1/auth/reset-password' : me + '/change-password';
    const harness = await RouterTestingHarness.create(path);
    const form = harness.routeNativeElement!.querySelector('form')!;
    if (!reset) form.querySelector<HTMLInputElement>('#currentPassword')!.value = legacy;
    const password = form.querySelector<HTMLInputElement>('#newPassword')!;
    const confirm = form.querySelector<HTMLInputElement>('#confirmPassword')!;
    password.value = confirm.value = 'A!' + 'a'.repeat(23);
    form.requestSubmit();
    harness.detectChanges();
    expect(form.querySelector('[role="alert"]')?.textContent).toContain('8–24');
    http.expectNone(url);

    password.value = confirm.value = '12345678';
    form.requestSubmit();
    harness.detectChanges();
    expect(form.querySelector('[role="alert"]')?.textContent).toContain('uppercase');
    http.expectNone(url);

    password.value = confirm.value = 'Abcdefg!';
    form.requestSubmit();
    const request = http.expectOne(url);
    expect(request.request.body.newPassword).toBe('Abcdefg!');
    if (reset) expect(request.request.body.token).toBe(token);
    else expect(request.request.body.currentPassword).toBe(legacy);
    request.flush(null, { status: 204, statusText: 'No Content' });
    await harness.fixture.whenStable();
  });

  it('shows the saved time zone in Settings and sends only the changed zone', async () => {
    const harness = await RouterTestingHarness.create('/profile/edit');
    const user = { id: 1, email: 'test@example.org', displayName: 'Alice', timezone: 'Europe/Paris' };
    http.expectOne({ method: 'GET', url: me }).flush(user);
    await vi.waitFor(() => {
      harness.detectChanges();
      expect(harness.routeNativeElement!.querySelector('form')).toBeTruthy();
    });
    const form = harness.routeNativeElement!.querySelector('form')!;
    const zone = form.querySelector<HTMLInputElement>('#zone')!;
    expect(zone.value).toBe(user.timezone);
    zone.value = 'Asia/Tokyo';
    form.requestSubmit();
    const update = http.expectOne({ method: 'PATCH', url: me });
    expect(update.request.body).toEqual({ timezone: 'Asia/Tokyo' });
    const updated = { ...user, timezone: 'Asia/Tokyo' };
    update.flush(updated);
    await vi.waitFor(() => expect(TestBed.inject(Router).url).toBe('/profile'));
    http.expectOne({ method: 'GET', url: me }).flush(updated);
    await vi.waitFor(() => {
      harness.detectChanges();
      expect(harness.routeNativeElement!.textContent).toContain('Asia/Tokyo');
    });
  });

  it('retries the same edit once and uses the rotated pair for logout', async () => {
    const saved = account.update(patch);
    http.expectOne({ method: 'PATCH', url: me }).flush({}, unauthorized);
    await Promise.resolve();
    const rotation = http.expectOne(refresh);
    expect(rotation.request.body).toEqual({ refreshToken: 'original' });
    rotation.flush(pair);
    await Promise.resolve();
    await Promise.resolve();
    const retry = http.expectOne({ method: 'PATCH', url: me });
    expect(retry.request.headers.get('Authorization')).toBe('Bearer next');
    expect(retry.request.body).toEqual(patch);
    retry.flush(patch);
    expect(await saved).toEqual(patch);
    const logout = account.logout();
    const end = http.expectOne('/api/v1/auth/logout');
    expect(end.request.body).toEqual({ refreshToken: 'rotated' });
    end.flush(null);
    await logout;
    expect(account.signedIn()).toBe(false);
  });

  it('ends the session and redirects if refresh fails', async () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const saved = account.update(patch);
    http.expectOne(me).flush({}, unauthorized);
    await Promise.resolve();
    http.expectOne(refresh).flush({}, unauthorized);
    await expect(saved).rejects.toMatchObject({ status: 401 });
    expect(navigate).toHaveBeenCalledWith('/login');
    expect(account.signedIn()).toBe(false);
  });

  it('shares a single rotation across simultaneous unauthorized requests', async () => {
    const results = Promise.all([account.profile(), account.update(patch)]);
    http.match(me).forEach((req) => req.flush({}, unauthorized));
    await Promise.resolve();
    http.expectOne(refresh).flush(pair);
    await Promise.resolve();
    await Promise.resolve();
    const retries = http.match(me);
    expect(retries).toHaveLength(2);
    retries.forEach((req) => req.flush({}));
    await results;
  });

  it('keeps the session on validation errors', async () => {
    const saved = account.update({ timezone: 'unknown' });
    http.expectOne(me).flush({}, { status: 400, statusText: 'Bad Request' });
    await expect(saved).rejects.toMatchObject({ status: 400 });
    expect(account.signedIn()).toBe(true);
  });

  it('does not restore a signed-out session when a late refresh arrives', async () => {
    const loading = account.profile();
    const logout = account.logout();
    http.expectOne(me).flush({}, unauthorized);
    await Promise.resolve();
    const rotation = http.expectOne(refresh);
    http.expectOne('/api/v1/auth/logout').flush(null);
    await logout;
    rotation.flush(pair);
    await expect(loading).rejects.toThrow('Session ended.');
    expect(account.signedIn()).toBe(false);
  });

  it('stops after a second 401 instead of refreshing in a loop', async () => {
    const saved = account.update(patch);
    http.expectOne(me).flush({}, unauthorized);
    await Promise.resolve();
    http.expectOne(refresh).flush(pair);
    await Promise.resolve();
    await Promise.resolve();
    http.expectOne(me).flush({}, unauthorized);
    await expect(saved).rejects.toMatchObject({ status: 401 });
    expect(account.signedIn()).toBe(false);
  });

  it('rotates an expired JWT for password change and signs out on success', async () => {
    const path = '/api/v1/users/me/change-password';
    const current = crypto.randomUUID();
    const next = crypto.randomUUID();
    const changed = account.changePassword(current, next);
    http.expectOne(path).flush({}, unauthorized);
    await Promise.resolve();
    http.expectOne(refresh).flush(pair);
    await Promise.resolve();
    await Promise.resolve();
    const retry = http.expectOne({ method: 'POST', url: path });
    expect(retry.request.headers.get('Authorization')).toBe('Bearer next');
    expect(retry.request.body).toEqual({ currentPassword: current, newPassword: next });
    retry.flush(null, { status: 204, statusText: 'No Content' });
    await changed;
    expect(account.signedIn()).toBe(false);
  });

  it('keeps the session on a wrong current password', async () => {
    const changed = account.changePassword('wrong', crypto.randomUUID());
    http
      .expectOne('/api/v1/users/me/change-password')
      .flush({}, { status: 400, statusText: 'Bad Request' });
    await expect(changed).rejects.toMatchObject({ status: 400 });
    expect(account.signedIn()).toBe(true);
  });

  it('sends recovery requests without bearer credentials and keeps tokens in the body', async () => {
    const email = 'test@example.org';
    const request = account.forgotPassword(email);
    const forgot = http.expectOne({ method: 'POST', url: '/api/v1/auth/forgot-password' });
    expect(forgot.request.headers.has('Authorization')).toBe(false);
    expect(forgot.request.body).toEqual({ email });
    forgot.flush(null, { status: 202, statusText: 'Accepted' });
    await request;
    const newPassword = crypto.randomUUID();
    const token = 'a'.repeat(43);
    const saved = account.resetPassword(token, newPassword);
    const reset = http.expectOne({ method: 'POST', url: '/api/v1/auth/reset-password' });
    expect(reset.request.headers.has('Authorization')).toBe(false);
    expect(reset.request.body).toEqual({ token, newPassword });
    reset.flush(null, { status: 204, statusText: 'No Content' });
    await saved;
    expect(account.signedIn()).toBe(false);
  });
});
