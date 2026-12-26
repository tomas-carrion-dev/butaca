import { HttpClient } from '@angular/common/http';
import { inject, Signal } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { defer, map, Observable, repeat, scan, startWith, switchMap, takeWhile, timer } from 'rxjs';
import type { OrderDetails } from '../../core/api/butaca-v1';
import { Answer, toAnswer } from './answers';
import { ORDERS, TIMEOUT_MS } from './purchases';

const FAST_MS = 1_000;
const SLOW_MS = 3_000;
/** After this long, a purchase takes more than usual. */
const USUAL_MS = 10_000;

const FINAL: readonly OrderDetails['status'][] = ['COMPLETED', 'CANCELLED', 'REFUNDED'];

export interface OrderProgress {
  /** The last one that arrived, also when a later question fails. */
  readonly order?: OrderDetails;
  readonly answer?: Answer<OrderDetails>['kind'];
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
    return toAnswer(http.get<OrderDetails>(url, { timeout: TIMEOUT_MS })).pipe(
      repeat({ delay: () => timer(wait()) }),
      takeWhile((answer) => !isLast(answer), true),
      scan(
        (known: OrderProgress, answer): OrderProgress => ({
          order: answer.kind === 'done' ? answer.value : known.order,
          answer: answer.kind,
        }),
        {},
      ),
      startWith({}),
    );
  });
}

function isLast(answer: Answer<OrderDetails>): boolean {
  return answer.kind === 'done'
    ? FINAL.includes(answer.value.status)
    : ['signed-out', 'not-found'].includes(answer.kind);
}

/** True when the page has waited longer than a purchase usually takes. */
export function longerThanUsual(): Signal<boolean> {
  return toSignal(timer(USUAL_MS).pipe(map(() => true)), { initialValue: false });
}
