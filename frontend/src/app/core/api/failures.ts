import { HttpErrorResponse } from '@angular/common/http';

export const statusOf = (error: unknown): number | undefined =>
  error instanceof HttpErrorResponse ? error.status : undefined;

export type Failure = 'signed-out' | 'not-found' | 'unknown';

/** Why something could not be read. */
export function failureOf(error: unknown): Failure | undefined {
  switch (statusOf(error)) {
    case undefined:
      return error === undefined ? undefined : 'unknown';
    case 401:
      return 'signed-out';
    // 400 is the answer to an address whose id is not even an id
    case 400:
    case 404:
      return 'not-found';
    default:
      return 'unknown';
  }
}
