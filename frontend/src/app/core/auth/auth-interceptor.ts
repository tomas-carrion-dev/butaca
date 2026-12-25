import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Session } from './session';

/** Adds the token only to our own API. */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const token = inject(Session).accessToken();
  return next(
    token && isOwnApi(request.url)
      ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
      : request,
  );
};

/** Compares the address that the browser will really call, not its text. */
function isOwnApi(url: string): boolean {
  const { origin, pathname } = new URL(url, document.baseURI);
  return origin === window.location.origin && pathname.startsWith('/api/');
}
