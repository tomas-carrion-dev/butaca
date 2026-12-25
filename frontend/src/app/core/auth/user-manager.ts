import { InjectionToken } from '@angular/core';
import { InMemoryWebStorage, UserManager, WebStorageStateStore } from 'oidc-client-ts';

export const SIGNED_IN_PATH = '/signed-in';
export const SILENT_LOGIN_PATH = '/silent-login';

/** Tokens live only in the memory of the page. See ADR 0008. */
export function createUserManager(): UserManager {
  const { origin } = window.location;
  return new UserManager({
    authority: 'http://localhost:8090/auth/realms/butaca',
    client_id: 'butaca-web',
    scope: 'openid profile',
    redirect_uri: origin + SIGNED_IN_PATH,
    silent_redirect_uri: origin + SILENT_LOGIN_PATH,
    post_logout_redirect_uri: origin + '/',
    // What the login needs to survive the trip to Keycloak. It is deleted on the way back
    stateStore: new WebStorageStateStore({ store: window.sessionStorage }),
    userStore: new WebStorageStateStore({ store: new InMemoryWebStorage() }),
    // Without a limit, an expired session would look alive while Keycloak does not answer
    maxSilentRenewTimeoutRetries: 2,
  });
}

export const USER_MANAGER = new InjectionToken<UserManager>('UserManager', {
  providedIn: 'root',
  factory: createUserManager,
});
