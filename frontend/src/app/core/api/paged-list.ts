import { httpResource, HttpResourceRef } from '@angular/common/http';
import { computed, linkedSignal, Signal, signal } from '@angular/core';
import { Failure, failureOf } from './failures';

/** Without a limit, a lost connection leaves the request waiting for minutes. */
export const TIMEOUT_MS = 10_000;

/** What every list of the API answers. */
interface Page<T> {
  readonly items: readonly T[];
  readonly nextCursor?: string;
}

export type Filters = Readonly<Record<string, string>>;

/** One reading of a list from its first page. Each one is another object, so they can be compared. */
interface Reading {
  readonly filters: Filters;
}

export interface PagedList<T> {
  /** Everything that arrived until now, and the cursor of the next page. */
  readonly shown: Signal<Page<T>>;
  readonly loading: Signal<boolean>;
  readonly failed: Signal<boolean>;
  /** Why the last page did not arrive. */
  readonly failure: Signal<Failure | undefined>;
  /** Asks for the next page, or again for the one that failed. */
  loadMore(): void;
  /** Forgets what it has and asks for the first page. */
  restart(): void;
}

/** A list of the API, page after page. Other filters start it again and cancel the request. */
export function pagedList<T>(
  url: string,
  filters: Signal<Filters> = signal({}).asReadonly(),
): PagedList<T> {
  const reading = linkedSignal<Reading>(() => ({ filters: filters() }));
  const cursor = linkedSignal<Reading, string | undefined>({
    source: reading,
    computation: () => undefined,
  });
  const page = pageAt<T>(url, reading, cursor);
  const shown = joinedPages(reading, page);
  return {
    shown,
    loading: page.isLoading,
    failed: computed(() => page.error() !== undefined),
    failure: computed(() => failureOf(page.error())),
    loadMore: () => {
      const { nextCursor } = shown();
      if (page.error()) {
        page.reload();
      } else if (nextCursor) {
        cursor.set(nextCursor);
      }
    },
    restart: () => reading.update(({ filters }) => ({ filters })),
  };
}

function pageAt<T>(
  url: string,
  reading: Signal<Reading>,
  cursor: Signal<string | undefined>,
): HttpResourceRef<Page<T> | undefined> {
  return httpResource<Page<T>>(() => ({
    url,
    params: { ...reading().filters, ...(cursor() && { cursor: cursor() }) },
    timeout: TIMEOUT_MS,
  }));
}

/** Adds each page that arrives to the previous ones, and starts again with a new reading. */
function joinedPages<T>(
  reading: Signal<Reading>,
  page: HttpResourceRef<Page<T> | undefined>,
): Signal<Page<T>> {
  return linkedSignal<{ reading: Reading; page?: Page<T> }, Page<T>>({
    source: () => ({ reading: reading(), page: page.hasValue() ? page.value() : undefined }),
    computation: (source, previous) => {
      const before = previous?.source.reading === source.reading ? previous.value : { items: [] };
      return source.page
        ? { ...source.page, items: [...before.items, ...source.page.items] }
        : before;
    },
  });
}
