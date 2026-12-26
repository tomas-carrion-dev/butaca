import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'butaca-forbidden-page',
  imports: [RouterLink],
  template: `
    <h1>You cannot open this page</h1>
    <p>Your account does not have permission. You can log out and use another one.</p>
    <a routerLink="/">Go to the shows</a>
  `,
})
export class ForbiddenPage {}
