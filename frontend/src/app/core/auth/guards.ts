import { inject } from '@angular/core';
import { CanActivateFn, RedirectCommand, Router } from '@angular/router';
import { Role, Session } from './session';

/** Hides a page from whoever does not have the role. The data behind it is protected by the API. */
export function roleGuard(role: Role): CanActivateFn {
  return async (_route, { url }) => {
    const session = inject(Session);
    const router = inject(Router);
    await session.resolved;
    if (session.status() !== 'signed-in') {
      void session.logIn(url);
      return false;
    }
    return (
      session.roles().includes(role) ||
      new RedirectCommand(router.parseUrl('/forbidden'), { skipLocationChange: true })
    );
  };
}

/** Guards the address where Keycloak returns. Nobody stays in it. */
export const completeLogin: CanActivateFn = async () => {
  const router = inject(Router);
  const returnTo = await inject(Session).completeLogin();
  return new RedirectCommand(router.parseUrl(returnTo ?? '/login-failed'), { replaceUrl: true });
};
