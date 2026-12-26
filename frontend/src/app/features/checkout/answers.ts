import { HttpErrorResponse } from '@angular/common/http';
import { catchError, map, Observable, of } from 'rxjs';
import type {
  HoldExpiredProblem,
  HoldNotActiveProblem,
  IdempotencyKeyReusedProblem,
  NotEnoughStockProblem,
  PurchaseLimitExceededProblem,
  RequestInProgressProblem,
  SalesClosedProblem,
  ShowNotOnSaleProblem,
  ValidationProblem,
} from '../../core/api/butaca-v1';

export type Problem =
  | HoldExpiredProblem
  | HoldNotActiveProblem
  | IdempotencyKeyReusedProblem
  | NotEnoughStockProblem
  | PurchaseLimitExceededProblem
  | RequestInProgressProblem
  | SalesClosedProblem
  | ShowNotOnSaleProblem
  | ValidationProblem;

/**
 * What came back after sending something. `unknown` is not a rejection: the server can have done it.
 * `left` when the buyer closed the page before the answer.
 */
export type Answer<T> =
  | { readonly kind: 'done'; readonly value: T }
  | { readonly kind: 'rejected'; readonly problem: Problem }
  | { readonly kind: 'signed-out' | 'not-found' | 'unknown' | 'left' };

export function toAnswer<T>(request: Observable<T>): Observable<Answer<T>> {
  return request.pipe(
    map((value): Answer<T> => ({ kind: 'done', value })),
    catchError((error: unknown) => of(answerOf(error))),
  );
}

function answerOf(error: unknown): Answer<never> {
  const problem = problemOf(error);
  if (problem) {
    return { kind: 'rejected', problem };
  }
  switch (statusOf(error)) {
    case 401:
      return { kind: 'signed-out' };
    case 404:
      return { kind: 'not-found' };
    default:
      return { kind: 'unknown' };
  }
}

/** Only our own problems have a type. */
export function problemOf(error: unknown): Problem | undefined {
  const body = error instanceof HttpErrorResponse ? (error.error as Partial<Problem> | null) : null;
  return body?.type?.startsWith('/problems/') ? (body as Problem) : undefined;
}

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
