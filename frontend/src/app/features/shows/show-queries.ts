import { httpResource, HttpResourceRef } from '@angular/common/http';
import { computed, linkedSignal, Signal } from '@angular/core';
import type {
  ShowAvailability,
  ShowDetails,
  ShowPage,
  ShowSummary,
} from '../../core/api/butaca-v1';

const SHOWS = '/api/v1/shows';

// The API rejects a longer search
export const MAX_SEARCH_LENGTH = 100;

interface ShownShows {
  readonly items: readonly ShowSummary[];
  readonly nextCursor?: string;
}

export interface ShowList {
  readonly shown: Signal<ShownShows>;
  readonly loading: Signal<boolean>;
  readonly failed: Signal<boolean>;
  /** Asks for the next page, or again for the one that failed. */
  loadMore(): void;
}

/** The shows that match a search, page after page. A new search cancels the previous request. */
export function showList(search: Signal<string>): ShowList {
  const cursor = linkedSignal<string, string | undefined>({
    source: search,
    computation: () => undefined,
  });
  const page = httpResource<ShowPage>(() => ({
    url: SHOWS,
    params: {
      ...(search() && { search: search() }),
      ...(cursor() && { cursor: cursor() }),
    },
  }));
  const shown = linkedSignal<{ search: string; page?: ShowPage }, ShownShows>({
    source: () => ({ search: search(), page: page.hasValue() ? page.value() : undefined }),
    computation: (source, previous) => {
      const before = previous?.source.search === source.search ? previous.value : { items: [] };
      return source.page
        ? { ...source.page, items: [...before.items, ...source.page.items] }
        : before;
    },
  });
  return {
    shown: shown.asReadonly(),
    loading: page.isLoading,
    failed: computed(() => page.error() !== undefined),
    loadMore: () => (page.error() ? page.reload() : cursor.set(shown().nextCursor)),
  };
}

export function showDetails(showId: Signal<string>): HttpResourceRef<ShowDetails | undefined> {
  return httpResource<ShowDetails>(() => showUrl(showId()));
}

export function showAvailability(
  showId: Signal<string>,
): HttpResourceRef<ShowAvailability | undefined> {
  return httpResource<ShowAvailability>(() => `${showUrl(showId())}/availability`);
}

// The id comes from the address, so it could contain anything
const showUrl = (showId: string) => `${SHOWS}/${encodeURIComponent(showId)}`;
