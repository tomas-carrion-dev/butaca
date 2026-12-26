import { httpResource, HttpResourceRef } from '@angular/common/http';
import { computed, Signal } from '@angular/core';
import type { ShowAvailability, ShowDetails, ShowSummary } from './butaca-v1';
import { Filters, PagedList, pagedList } from './paged-list';

const SHOWS = '/api/v1/shows';

// The API rejects a longer search
export const MAX_SEARCH_LENGTH = 100;

/** The shows that match a search, page after page. A new search cancels the previous request. */
export function showList(search: Signal<string>): PagedList<ShowSummary> {
  return pagedList(
    SHOWS,
    computed((): Filters => (search() ? { search: search() } : {})),
  );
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
