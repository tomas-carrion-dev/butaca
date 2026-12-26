import { Component, inject } from '@angular/core';
import { Router } from '@angular/router';
import { Session } from '../../core/auth/session';
import { Button } from '../../shared/button/button';

/** The way back to this same page after the session ended. */
@Component({
  selector: 'butaca-signed-out',
  imports: [Button],
  styleUrl: './signed-out.css',
  template: `
    <p>Log in again and you return to this page.</p>
    <button type="button" butacaButton (click)="logIn()">Log in</button>
  `,
})
export class SignedOut {
  private readonly session = inject(Session);
  private readonly router = inject(Router);

  protected logIn(): void {
    void this.session.logIn(this.router.url);
  }
}
