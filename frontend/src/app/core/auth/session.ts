import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { ErrorResponse, User } from 'oidc-client-ts';
import { SIGNED_IN_PATH, USER_MANAGER } from './user-manager';

export type SessionStatus = 'resolving' | 'anonymous' | 'signed-in';
export type Role = 'buyer' | 'organizer' | 'gate-staff';

/** Who uses the website. It only decides what is shown: the API checks every request again. */
@Injectable({ providedIn: 'root' })
export class Session {
  private readonly users = inject(USER_MANAGER);
  private readonly router = inject(Router);

  /** Undefined until we know whether there is a session. */
  private readonly user = signal<User | null | undefined>(undefined);
  private readonly logoutError = signal(false);
  private markResolved!: () => void;

  /** Ends when the status stops being `resolving`. */
  readonly resolved = new Promise<void>((resolve) => (this.markResolved = resolve));

  readonly status = computed<SessionStatus>(() => {
    const user = this.user();
    if (user === undefined) {
      return 'resolving';
    }
    return user === null ? 'anonymous' : 'signed-in';
  });
  readonly name = computed(() => this.user()?.profile.name ?? '');
  readonly roles = computed(() => rolesOf(this.user()));
  readonly logoutFailed = this.logoutError.asReadonly();

  constructor() {
    const { events } = this.users;
    events.addUserLoaded((user) => this.resolveAs(user));
    events.addUserUnloaded(() => this.resolveAs(null));
    events.addSilentRenewError(() => this.users.removeUser());
  }

  /**
   * An expired token is left out: the API rejects it even in a public request. The session goes on,
   * because the renewal may be on its way. If it fails, the person becomes anonymous.
   */
  accessToken(): string | undefined {
    const user = this.user();
    return user && !user.expired ? user.access_token : undefined;
  }

  /** Looks for a session in Keycloak, without leaving the page. */
  async recover(): Promise<void> {
    if (window.location.pathname === SIGNED_IN_PATH) {
      return; // completeLogin answers it
    }
    try {
      await this.users.signinSilent();
    } catch (error) {
      if (!(error instanceof ErrorResponse && error.error === 'login_required')) {
        report('The session could not be recovered', error);
      }
      this.resolveAs(null);
    }
  }

  /** Goes to Keycloak. Afterwards the person returns to the given address of the website. */
  async logIn(returnTo: string): Promise<void> {
    try {
      await this.users.signinRedirect({ state: returnTo });
    } catch (error) {
      report('The login could not start', error);
      await this.router.navigateByUrl('/login-failed', { skipLocationChange: true });
    }
  }

  /** Ends the trip to Keycloak and gives the address to return to, or null if the login failed. */
  async completeLogin(): Promise<string | null> {
    const answer = window.location.href;
    // Before anything can fail, so the code never stays in the address
    window.history.replaceState(null, '', SIGNED_IN_PATH);
    try {
      const { state } = await this.users.signinRedirectCallback(answer);
      return isInternal(state) ? state : '/';
    } catch (error) {
      report('The login could not finish', error);
      this.resolveAs(null);
      return null;
    }
  }

  async logOut(): Promise<void> {
    const idToken = this.user()?.id_token;
    this.logoutError.set(false);
    try {
      const address = await this.users.metadataService.getEndSessionEndpoint();
      if (!address || !idToken) {
        throw new Error('Keycloak gave no address or no ID token');
      }
      await this.users.removeUser();
      leaveWith(address, {
        id_token_hint: idToken,
        post_logout_redirect_uri: this.users.settings.post_logout_redirect_uri ?? '',
      });
    } catch (error) {
      report('The logout could not finish', error);
      this.logoutError.set(true);
    }
  }

  private resolveAs(user: User | null): void {
    this.user.set(user);
    this.markResolved();
  }
}

function rolesOf(user: User | null | undefined): readonly string[] {
  const access = user?.profile['realm_access'] as { roles?: string[] } | undefined;
  return access?.roles ?? [];
}

function isInternal(address: unknown): address is string {
  return typeof address === 'string' && /^\/(?![/\\])/.test(address);
}

/** Only the message: the error of a login can carry its code. */
function report(what: string, error: unknown): void {
  console.error(what, error instanceof Error ? error.message : '');
}

/** Sends a form, because a link would leave the token in the address. */
function leaveWith(address: string, fields: Record<string, string>): void {
  const form = document.createElement('form');
  form.method = 'post';
  form.action = address;
  for (const [name, value] of Object.entries(fields)) {
    const input = document.createElement('input');
    input.type = 'hidden';
    input.name = name;
    input.value = value;
    form.append(input);
  }
  document.body.append(form);
  form.submit();
}
