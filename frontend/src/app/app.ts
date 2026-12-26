import { Component, inject } from '@angular/core';
import { Router, RouterLink, RouterOutlet } from '@angular/router';
import { Session } from './core/auth/session';
import { Button } from './shared/button/button';
import { Message } from './shared/message/message';

@Component({
  selector: 'butaca-root',
  imports: [Button, Message, RouterLink, RouterOutlet],
  styleUrl: './app.css',
  template: `
    <header>
      <a class="home" routerLink="/">Butaca</a>
      @switch (session.status()) {
        @case ('anonymous') {
          <button type="button" butacaButton variant="quiet" (click)="logIn()">Log in</button>
        }
        @case ('signed-in') {
          @if (session.roles().includes('buyer')) {
            <a class="shortcut" routerLink="/tickets">My tickets</a>
          }
          @if (session.roles().includes('gate-staff')) {
            <a class="shortcut" routerLink="/check-in">Check-in</a>
          }
          <div class="account">
            <span>{{ session.name() }}</span>
            <button type="button" butacaButton variant="quiet" (click)="session.logOut()">
              Log out
            </button>
          </div>
          @if (session.logoutFailed()) {
            <butaca-message kind="error">
              We could not log you out. Try again in a moment.
            </butaca-message>
          }
        }
      }
    </header>
    <main>
      <router-outlet />
    </main>
  `,
})
export class App {
  protected readonly session = inject(Session);
  private readonly router = inject(Router);

  protected logIn(): void {
    const { url } = this.router;
    // Nobody wants to return to the page that says that the login failed
    void this.session.logIn(url === '/login-failed' ? '/' : url);
  }
}
