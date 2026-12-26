export type SalesStatus = 'not-open' | 'open' | 'closed';

/** Only to explain the page. The server decides who can buy, and when. */
export function salesStatus(
  show: { readonly salesOpenAt: string; readonly startsAt: string },
  now: number,
): SalesStatus {
  if (now >= Date.parse(show.startsAt)) {
    return 'closed';
  }
  return now < Date.parse(show.salesOpenAt) ? 'not-open' : 'open';
}
