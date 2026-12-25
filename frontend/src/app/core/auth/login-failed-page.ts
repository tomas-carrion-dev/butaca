import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'butaca-login-failed-page',
  imports: [RouterLink],
  template: `
    <h1>We could not log you in</h1>
    <p>Try again in a moment. You can still see the shows without an account.</p>
    <a routerLink="/">Go to the shows</a>
  `,
})
export class LoginFailedPage {}
