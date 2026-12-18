import { Location } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Account, errorMessage } from '../../core/account';
import { newPasswordError, passwordHint } from '../../shared/password-policy';
import { PasswordToggle } from '../../shared/password-toggle';

@Component({ imports: [PasswordToggle, RouterLink], templateUrl: './password-page.html' })
export class PasswordPage {
  private route = inject(ActivatedRoute);
  readonly account = inject(Account);
  readonly mode: 'forgot' | 'reset' | 'change' = this.route.snapshot.data['mode'];
  readonly sent = signal(false);
  readonly passwordHint = passwordHint;
  readonly error = signal('');
  private token = '';
  readonly missingLink: boolean;

  constructor() {
    if (this.mode === 'reset') {
      this.token = new URLSearchParams(this.route.snapshot.fragment ?? '').get('token') ?? '';
      inject(Location).replaceState('/reset-password');
    }
    this.missingLink = this.mode === 'reset' && !/^[A-Za-z0-9_-]{43}$/.test(this.token);
  }

  async submit(form: HTMLFormElement) {
    if (this.account.busy() || this.missingLink || this.sent()) return;
    this.error.set('');
    const data = new FormData(form);
    this.account.busy.set(true);
    try {
      if (this.mode === 'forgot') {
        await this.account.forgotPassword(String(data.get('email')).trim());
        this.sent.set(true);
        return;
      }
      const password = String(data.get('newPassword'));
      const passwordError = newPasswordError(password);
      if (passwordError) {
        this.error.set(passwordError);
      } else if (password !== data.get('confirmPassword')) {
        this.error.set('The new passwords do not match.');
      } else if (this.mode === 'change') {
        await this.account.changePassword(String(data.get('currentPassword')), password);
      } else {
        await this.account.resetPassword(this.token, password);
      }
    } catch (error) {
      this.error.set(errorMessage(error));
    } finally {
      this.account.busy.set(false);
    }
  }
}
