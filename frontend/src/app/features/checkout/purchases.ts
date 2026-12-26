import { HttpClient, HttpErrorResponse, httpResource, HttpResourceRef } from '@angular/common/http';
import { DestroyRef, inject, Injectable, Signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { lastValueFrom, Observable, retry, throwError, timer } from 'rxjs';
import type {
  HoldDetails,
  OrderDetails,
  OrderPage,
  PlaceHoldRequest,
  StartOrderRequest,
} from '../../core/api/butaca-v1';
import { statusOf } from '../../core/api/failures';
import { Answer, problemOf, toAnswer } from './answers';

const HOLDS = '/api/v1/holds';
export const ORDERS = '/api/v1/orders';

/** Without a limit, a lost connection leaves the request waiting for minutes. */
export const TIMEOUT_MS = 10_000;

const WAITS_MS = [1_000, 2_000, 4_000];
/** Whatever the server asks for, the buyer does not wait longer than this. */
const LONGEST_WAIT_MS = 10_000;
const NO_ANSWER = [0, 502, 503, 504];

/** A hold and the moment when it arrived, on a clock that nobody can change. */
export interface ReceivedHold {
  readonly hold: HoldDetails;
  readonly receivedAt: number;
}

export function receivedHold(holdId: Signal<string>): HttpResourceRef<ReceivedHold | undefined> {
  return httpResource<ReceivedHold>(
    () => ({ url: `${HOLDS}/${encodeURIComponent(holdId())}`, timeout: TIMEOUT_MS }),
    { parse: (hold) => ({ hold: hold as HoldDetails, receivedAt: performance.now() }) },
  );
}

/** How many tickets of the show the buyer can still get. */
export const allowanceRequest = (showId: string) => ({
  url: `/api/v1/shows/${encodeURIComponent(showId)}/allowance`,
  timeout: TIMEOUT_MS,
});

/** The latest orders of the buyer, of any show. */
export function latestOrders(): HttpResourceRef<OrderPage | undefined> {
  return httpResource<OrderPage>(() => ({ url: ORDERS, timeout: TIMEOUT_MS }));
}

/** What the buyer sends. Provide it in the component: the answers stop when it closes. */
@Injectable()
export class Purchases {
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);

  /** With the same key, trying again gives the same hold. */
  placeHold(key: string, request: PlaceHoldRequest): Promise<Answer<HoldDetails>> {
    return this.answer(this.http.post<HoldDetails>(HOLDS, request, withKey(key)));
  }

  releaseHold(holdId: string): Promise<Answer<unknown>> {
    return this.answer(
      this.http.delete(`${HOLDS}/${encodeURIComponent(holdId)}`, { timeout: TIMEOUT_MS }),
    );
  }

  /**
   * A hold is paid once, so its id is the key: even after a reload, the same payment gives the same
   * order. That makes it safe to try again when no answer arrives.
   */
  pay(request: StartOrderRequest): Promise<Answer<OrderDetails>> {
    return this.answer(
      this.http
        .post<OrderDetails>(ORDERS, request, withKey(request.holdId))
        .pipe(retry({ count: WAITS_MS.length, delay: waitToRetry })),
    );
  }

  private answer<T>(request: Observable<T>): Promise<Answer<T>> {
    return lastValueFrom(toAnswer(request).pipe(takeUntilDestroyed(this.destroyRef)), {
      defaultValue: { kind: 'left' },
    });
  }
}

const withKey = (key: string) => ({ headers: { 'Idempotency-Key': key }, timeout: TIMEOUT_MS });

function waitToRetry(error: unknown, attempt: number): Observable<unknown> {
  const wait = WAITS_MS[attempt - 1];
  if (problemOf(error)?.type === '/problems/request-in-progress') {
    return timer(retryAfterMs(error) ?? wait);
  }
  return NO_ANSWER.includes(statusOf(error) ?? -1) ? timer(wait) : throwError(() => error);
}

function retryAfterMs(error: unknown): number | undefined {
  const seconds = Number(
    error instanceof HttpErrorResponse ? error.headers.get('Retry-After') : undefined,
  );
  return seconds > 0 ? Math.min(seconds * 1_000, LONGEST_WAIT_MS) : undefined;
}
