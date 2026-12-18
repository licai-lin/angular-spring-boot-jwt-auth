import { inject } from '@angular/core';
import { Router, Routes } from '@angular/router';
import { Account } from './core/account';
import { AuthPage } from './features/auth/auth-page';
import { PasswordPage } from './features/password/password-page';
import { ProfilePage } from './features/profile/profile-page';

// Angular runs these functions (called guards) before opening a page listed with canActivate.
// inject() asks Angular for a service, such as Account to check the sign-in status.
// If the check returns true, Angular opens the page. Otherwise, || evaluates the
// right side and parseUrl() builds a URL that tells Angular where to redirect.
const member = () => inject(Account).signedIn() || inject(Router).parseUrl('/login');

// The ! reverses the check so only signed-out visitors can open guest pages.
const guest = () => !inject(Account).signedIn() || inject(Router).parseUrl('/profile');

// app.config.ts passes this list to Angular's router. The first matching route wins.
// For example, the path 'login' matches /login and the component is the page Angular shows.
export const routes: Routes = [
  // Both routes use AuthPage. The page reads the register flag from data to choose the form.
  { path: 'login', component: AuthPage, canActivate: [guest] },
  { path: 'register', component: AuthPage, canActivate: [guest], data: { register: true } },

  // PasswordPage reads data.mode to choose which password form to display.
  {
    path: 'forgot-password',
    component: PasswordPage,
    canActivate: [guest],
    data: { mode: 'forgot' },
  },
  {
    path: 'reset-password',
    component: PasswordPage,
    canActivate: [guest],
    data: { mode: 'reset' },
  },
  // Changing a password from the profile requires the user to be signed in.
  {
    path: 'profile/change-password',
    component: PasswordPage,
    canActivate: [member],
    data: { mode: 'change' },
  },

  // ProfilePage shows the edit form when data.edit is true and the profile view otherwise.
  { path: 'profile/edit', component: ProfilePage, canActivate: [member], data: { edit: true } },

  { path: 'profile', component: ProfilePage, canActivate: [member] },

  // Keep the ** wildcard last. It sends any unmatched URL, including /, to /login.
  { path: '**', redirectTo: 'login' },
];
