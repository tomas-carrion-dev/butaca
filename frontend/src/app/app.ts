import { Component, inject } from '@angular/core';
import { Router, RouterOutlet } from '@angular/router';
import { Session } from './core/auth/session';

@Component({
  selector: 'butaca-root',
  imports: [RouterOutlet],
  template: `
    <header>
      @switch (session.status()) {
        @case ('anonymous') {
          <button type="button" (click)="logIn()">Log in</button>
        }
        @case ('signed-in') {
          <span>{{ session.name() }}</span>
          <button type="button" (click)="session.logOut()">Log out</button>
          @if (session.logoutFailed()) {
            <p role="alert">We could not log you out. Try again in a moment.</p>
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
