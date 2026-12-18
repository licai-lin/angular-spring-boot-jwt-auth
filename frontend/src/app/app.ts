import { Component, inject, signal } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Account, errorMessage } from './core/account';

// @Component tells Angular how to display the App class.
@Component({
  // Angular renders this root component inside <app-root> in index.html.
  selector: 'app-root',

  // These imports let the template link to routes, highlight the active link,
  // and display the current page inside <router-outlet>.
  imports: [RouterLink, RouterLinkActive, RouterOutlet],

  // The template is the HTML that uses this class's data and methods.
  templateUrl: './app.html',
})

export class App {
  
  // inject() asks Angular for the shared Account service. create new instance of Account only if the injector has not already created one. Otherwise, it reuses the existing instance.
  account = inject(Account);

  // A signal holds a value that can change. The template reads it with error().
  // Calling .set() updates the value so Angular can refresh the displayed message.
  error = signal('');

  // The Log out button calls this method through (click)="logout()".
  async logout() {
    // The button stays disabled while busy() is true. Clear any previous error.
    this.account.busy.set(true);
    this.error.set('');

    try {
      // Wait for the logout request to finish. If it fails, execution moves to catch.
      await this.account.logout();

    } catch (error) {

      // The session may have expired during the request. Only show an error
      // if the user is still signed in.
      if (this.account.signedIn()) this.error.set(errorMessage(error));
    } finally {

      // finally runs whether logout succeeded or failed.
      this.account.busy.set(false);
    }
  }
}
