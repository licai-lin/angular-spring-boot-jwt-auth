import { JsonPipe } from '@angular/common';
import { RequestHistory } from '../../core/api';
import { Component, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Account, Details, Profile, errorMessage } from '../../core/account';
import { DetailsFields, readDetails } from '../../shared/details-fields';

@Component({
  imports: [RouterLink, DetailsFields, JsonPipe],
  template: `
    <h1>{{ edit ? 'Settings' : 'My profile' }}</h1>
    @if (message) {
      <p role="status">{{ message }}</p>
    }
    @if (profile(); as user) {
      @if (edit) {
        <form #form (submit)="$event.preventDefault(); save(form, user)">
          <app-details [details]="user" />
          <button class="primary" [disabled]="account.busy()">Save changes</button>
          <p class="secondary"><a routerLink="/profile">Cancel</a></p>
        </form>
      } @else {
        <dl class="divide-y divide-black/10 wrap-anywhere">
          <div>
            <dt>Display name</dt>
            <dd>{{ user.displayName || 'Not set' }}</dd>
          </div>
          <div>
            <dt>Email address</dt>
            <dd>{{ user.email }}</dd>
          </div>
          <div>
            <dt>Time zone</dt>
            <dd>{{ user.timezone }}</dd>
          </div>
        </dl>
        <a routerLink="/profile/edit" class="primary">Settings</a>
        <p class="secondary"><a routerLink="/profile/change-password">Change password</a></p>
        <details class="mt-6 border-t border-black/10 pt-4 text-sm">
          <summary class="cursor-pointer font-bold text-forest">JWT inspector</summary>
          <p class="mt-4">Access token expires in {{ account.seconds() }} seconds.</p>
          <p class="text-muted">Automatic refresh starts 30 seconds before expiry.</p>
          <button class="outline-action my-3" [disabled]="account.busy()" (click)="account.refresh()">
            Refresh token
          </button>
          @if (account.refreshError()) {
            <p role="alert">{{ account.refreshError() }}</p>
          }
          <h2 class="font-bold">JWT claims</h2>
          <pre class="my-3 rounded-lg bg-forest/5 p-3 text-xs whitespace-pre-wrap wrap-anywhere">{{ account.claims() | json }}</pre>
          <h2 class="font-bold">Requests</h2>
          @for (entry of history.entries(); track entry) {
            <div class="flex justify-between gap-2 border-b border-black/5 py-2 text-xs">
              <span class="wrap-anywhere">{{ entry.method }} {{ entry.path }}</span>
              <span class="shrink-0">{{ entry.status || 'ERR' }} · {{ entry.ms }} ms</span>
            </div>
          }
        </details>
      }
    } @else if (!error()) {
      <p class="subtitle">Loading profile…</p>
    }
    @if (error()) {
      <p role="alert">{{ error() }}</p>
      @if (!profile()) {
        <button class="primary" (click)="load()">Try again</button>
      }
    }
  `,
})
export class ProfilePage {
  private router = inject(Router);
  account = inject(Account);
  history = inject(RequestHistory);

  // !! to ensure a boolean value even when the route data is missing,
  // if edit is true, then !!true is true; if it is missing, !!undefined is false.
  edit = !!inject(ActivatedRoute).snapshot.data['edit'];

  profile = signal<Profile | null>(null);
  error = signal('');
  message = this.account.notice();
  constructor() {
    this.account.notice.set('');
    void this.load();
  }

  async load() {
    this.error.set('');
    try {
      this.profile.set(await this.account.profile());
    } catch (error) {
      this.error.set(errorMessage(error));
    }
  }

  async save(form: HTMLFormElement, user: Profile) {
    if (this.account.busy()) return;
    const fields = readDetails(new FormData(form));
    const patch: Partial<Details> = {};
    if (fields.displayName !== user.displayName) patch.displayName = fields.displayName;
    if (fields.timezone !== user.timezone) patch.timezone = fields.timezone;
    if (!Object.keys(patch).length) {
      this.error.set('No changes to save.');
      return;
    }

    this.account.busy.set(true);
    this.error.set('');
    
    try {
      await this.account.update(patch);
      this.account.notice.set('Profile updated.');
      await this.router.navigateByUrl('/profile');
    } catch (error) {
      this.error.set(errorMessage(error));
    } finally {
      this.account.busy.set(false);
    }
  }
}
