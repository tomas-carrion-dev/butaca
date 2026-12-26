import { HttpClient } from '@angular/common/http';
import { inject, Signal } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import {
  catchError,
  defer,
  map,
  Observable,
  of,
  repeat,
  scan,
  startWith,
  switchMap,
  takeWhile,
  timer,
} from 'rxjs';
import type { OrderDetails } from '../../core/api/butaca-v1';
import { Failure, failureOf } from '../../core/api/failures';
import { ORDERS, TIMEOUT_MS } from './purchases';

const FAST_MS = 1_000;
const SLOW_MS = 3_000;
/** After this long, a purchase takes more than usual. */
const USUAL_MS = 10_000;

const FINAL: readonly OrderDetails['status'][] = ['COMPLETED', 'CANCELLED', 'REFUNDED'];

export interface OrderProgress {
  /** The last one that arrived, also when a later question fails. */
  readonly order?: OrderDetails;
  /** Why the last question failed. */
  readonly failure?: Failure;
}

/**
 * Asks for an order until it cannot change any more. It is a stream because each question waits for
 * the previous answer, and leaving the page stops it.
 */
export function orderProgress(orderId: Signal<string>): Signal<OrderProgress> {
  const http = inject(HttpClient);
  const progress = toObservable(orderId).pipe(switchMap((id) => ask(http, id)));
  return toSignal(progress, { initialValue: {} });
}

function ask(http: HttpClient, orderId: string): Observable<OrderProgress> {
  const url = `${ORDERS}/${encodeURIComponent(orderId)}`;
  return defer(() => {
    const startedAt = performance.now();
    const wait = () => (performance.now() - startedAt < USUAL_MS ? FAST_MS : SLOW_MS);
    return http.get<OrderDetails>(url, { timeout: TIMEOUT_MS }).pipe(
      map((order): OrderProgress => ({ order })),
      catchError((error: unknown) => of<OrderProgress>({ failure: failureOf(error) })),
      repeat({ delay: () => timer(wait()) }),
      takeWhile((progress) => !isLast(progress), true),
      scan(
        (known: OrderProgress, { order, failure }): OrderProgress => ({
          order: order ?? known.order,
          failure,
        }),
        {},
      ),
      startWith({}),
    );
  });
}

function isLast({ order, failure }: OrderProgress): boolean {
  return order ? FINAL.includes(order.status) : failure !== 'unknown';
}

/** True when the page has waited for an order longer than a purchase usually takes. */
export function longerThanUsual(orderId: Signal<string>): Signal<boolean> {
  const late = () =>
    timer(USUAL_MS).pipe(
      map(() => true),
      startWith(false),
    );
  return toSignal(toObservable(orderId).pipe(switchMap(late)), { initialValue: false });
}
