import { DatePipe } from '@angular/common';
import { Component, computed, ElementRef, signal, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { TicketDetails } from '../../core/api/butaca-v1';
import { pagedList } from '../../core/api/paged-list';
import { ZonePipe } from '../../shared/zone/zone-pipe';
import { count } from './count';
import { ListProgress } from './list-progress';
import { TicketEntry } from './ticket-entry';

@Component({
  selector: 'butaca-tickets-page',
  imports: [DatePipe, ListProgress, RouterLink, TicketEntry, ZonePipe],
  styleUrls: ['./list-page.css', './tickets-page.css'],
  template: `
    <h1 #heading tabindex="-1">My tickets</h1>
    <p><a routerLink="/orders">Your purchases</a></p>

    <div role="status">
      @if (empty()) {
        <h2>You do not have tickets yet</h2>
        <p><a routerLink="/">See all the shows</a></p>
      } @else {
        <p>{{ summary() }}</p>
      }
    </div>

    @if (purchases().length > 0) {
      <div class="purchases">
        @for (purchase of purchases(); track purchase.orderId) {
          <section>
            <h2>{{ purchase.showTitle }}</h2>
            <p class="when">
              <time [attr.datetime]="purchase.showStartsAt"
                >{{ purchase.showStartsAt | date: 'EEEE d MMMM y, HH:mm' }}
                <span>{{ purchase.showStartsAt | butacaZone }}</span></time
              >
            </p>
            <p>{{ purchase.venue }}, {{ purchase.sectionName }}</p>
            <ul>
              @for (ticket of purchase.tickets; track ticket.ticketId) {
                <li>
                  <butaca-ticket-entry
                    [ticket]="ticket"
                    [open]="openTicketId() === ticket.ticketId"
                    (toggled)="toggle(ticket.ticketId)"
                    (outdated)="loadAgain()"
                  />
                </li>
              }
            </ul>
          </section>
        }
      </div>
    }
    <butaca-list-progress [list]="list" items="tickets" />
  `,
})
export class TicketsPage {
  private readonly heading = viewChild.required<ElementRef<HTMLElement>>('heading');

  protected readonly list = pagedList<TicketDetails>('/api/v1/tickets');
  protected readonly purchases = computed(() => byPurchase(this.list.shown().items));
  protected readonly empty = computed(
    () => this.purchases().length === 0 && !this.list.loading() && !this.list.failed(),
  );
  protected readonly summary = computed(() => {
    const { items, nextCursor } = this.list.shown();
    if (items.length === 0) {
      return this.list.loading() ? 'Loading your tickets' : '';
    }
    const tickets = count(items.length, 'ticket');
    return nextCursor ? `First ${tickets}` : tickets;
  });

  /** Only one: with two codes in view, the reader at the door can read the wrong one. */
  protected readonly openTicketId = signal<string | undefined>(undefined);

  protected toggle(ticketId: string): void {
    this.openTicketId.update((open) => (open === ticketId ? undefined : ticketId));
  }

  protected loadAgain(): void {
    this.openTicketId.set(undefined);
    this.list.restart();
    // The button that had the focus is about to disappear
    this.heading().nativeElement.focus();
  }
}

/** The show, the date, the venue and the section are the same in all the tickets of a purchase. */
type Purchase = Pick<
  TicketDetails,
  'orderId' | 'showTitle' | 'showStartsAt' | 'venue' | 'sectionName'
> & { readonly tickets: readonly TicketDetails[] };

/** From all the pages together, so a purchase split between two of them is still one group. */
function byPurchase(tickets: readonly TicketDetails[]): readonly Purchase[] {
  const groups = new Map<string, TicketDetails[]>();
  for (const ticket of tickets) {
    groups.set(ticket.orderId, [...(groups.get(ticket.orderId) ?? []), ticket]);
  }
  return [...groups.values()].map((group) => ({ ...group[0], tickets: group }));
}
