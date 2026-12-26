import { httpResource, HttpResourceRef } from '@angular/common/http';
import { Signal } from '@angular/core';
import type { CredentialDetails, OrderDetails, TicketDetails } from '../../core/api/butaca-v1';
import { PagedList, pagedList, TIMEOUT_MS } from '../../core/api/paged-list';

const TICKETS = '/api/v1/tickets';
const ORDERS = '/api/v1/orders';

/** The tickets of the buyer, newest first. The ones of a purchase come together. */
export const ticketList = (): PagedList<TicketDetails> => pagedList(TICKETS);

/** The orders of the buyer, newest first. */
export const orderList = (): PagedList<OrderDetails> => pagedList(ORDERS);

/** What the QR code of a ticket says. Whoever has it enters. */
export function ticketCredential(
  ticketId: Signal<string>,
): HttpResourceRef<CredentialDetails | undefined> {
  return httpResource<CredentialDetails>(() => ({
    url: `${TICKETS}/${encodeURIComponent(ticketId())}/credential`,
    timeout: TIMEOUT_MS,
  }));
}
