import { Component, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Account, errorMessage } from '../../core/account';
import { DetailsFields, readDetails } from '../../shared/details-fields';
import { newPasswordError, passwordHint } from '../../shared/password-policy';
import { PasswordToggle } from '../../shared/password-toggle';

@Component({
  imports: [PasswordToggle, RouterLink, DetailsFields],
  templateUrl: './auth-page.html',
})

export class AuthPage {
  private router = inject(Router);
  account = inject(Account);
  register = !!inject(ActivatedRoute).snapshot.data['register'];
  readonly passwordHint = passwordHint;
  error = signal('');
  message = this.account.notice();
  constructor() {
    this.account.notice.set('');
  }
  async submit(form: HTMLFormElement) {

    if (this.account.busy()) return;
    const data = new FormData(form);
    const email = String(data.get('email')).trim();
    const password = String(data.get('password'));
    this.message = '';

    const passwordError = this.register ? newPasswordError(password) : '';
    if (passwordError) {
      this.error.set(passwordError);
      return;
    }

    this.account.busy.set(true);
    this.error.set('');

    try {
      if (this.register) {
        data.set('timezone', Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC');
        await this.account.register({ email, password, ...readDetails(data) });
        this.account.notice.set('Account created. Log in to continue.');
        await this.router.navigateByUrl('/login');
      } else {
        await this.account.login({ email, password });
        await this.router.navigateByUrl('/profile');
      }
    } catch (error) {
      this.error.set(errorMessage(error));
    } finally {
      this.account.busy.set(false);
    }
  }
}
